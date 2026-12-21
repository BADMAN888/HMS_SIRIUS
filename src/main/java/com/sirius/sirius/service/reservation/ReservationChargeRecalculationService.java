
package com.sirius.sirius.service.reservation;

import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.FacilityEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.AccrualSource;
import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.enums.FolioStatus;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class ReservationChargeRecalculationService {

    private final ReservationRepository reservationRepository;
    private final AccrualRepository accrualRepository;
    private final FolioRepository folioRepository;
    private final ReservationAccrualService accrualService;
    private final Clock clock;

    public void recalculate(ReservationEntity reservation) {
        if (reservation == null || reservation.getId() == null) {
            throw new ConflictException(
                    "Reservation must be saved before recalculation"
            );
        }

        ReservationEntity lockedReservation = reservationRepository
                .findByIdForUpdate(reservation.getId())
                .orElseThrow(() ->
                        new NotFoundException(
                                "Reservation not found: " + reservation.getId()
                        )
                );

        LocalDate today = LocalDate.now(clock);

        List<AccrualEntity> currentAccruals = accrualRepository
                .findAllByReservationId(lockedReservation.getId())
                .stream()
                .filter(this::isCurrentAutomaticAccrual)
                .filter(accrual ->
                        !accrual.getServiceDate().isBefore(today)
                )
                .toList();

        if (currentAccruals.isEmpty()) {
            List<FolioEntity> folios = lockedReservation.getFolios() == null ? List.of() : lockedReservation.getFolios();
            FolioEntity target = null;
            if (!folios.isEmpty()) {
                List<FolioEntity> open = folios.stream().filter(f -> f.getStatus() == FolioStatus.OPEN).toList();
                if (open.size() != 1) {
                    throw new ConflictException("Для нових нарахувань потрібен один відкритий Folio");
                }
                target = folioRepository.findByIdForUpdate(open.get(0).getId())
                        .orElseThrow(() -> new NotFoundException("Folio not found"));
                if (target.getStatus() != FolioStatus.OPEN) throw new ConflictException("Folio is closed");
            }
            accrualService.createFromDate(lockedReservation, today);
            if (target != null) {
                for (AccrualEntity row : accrualRepository.findAllByReservationId(lockedReservation.getId())) {
                    if (isCurrentAutomaticAccrual(row) && row.getFolio() == null && !row.getServiceDate().isBefore(today)) {
                        row.setFolio(target);
                        accrualRepository.save(row);
                    }
                }
                recalculateAffectedFolios(Map.of(target.getId(), target));
            }
            return;
        }

        Map<Long, FolioEntity> affectedFolios =
                lockAndValidateAffectedFolios(currentAccruals);

        validateNoOverpayment(currentAccruals, affectedFolios);

        for (AccrualEntity original : currentAccruals) {
            original.setReversed(true);
        }

        accrualRepository.saveAllAndFlush(currentAccruals);

        accrualService.createFromDate(lockedReservation, today);

        if (!affectedFolios.isEmpty()) {
            Map<Long, Set<Long>> foliosByComponent = new LinkedHashMap<>();
            for (AccrualEntity original : currentAccruals) {
                if (original.getFolio() != null && original.getSourceRateComponent() != null) {
                    foliosByComponent.computeIfAbsent(original.getSourceRateComponent().getId(), k -> new LinkedHashSet<>())
                            .add(original.getFolio().getId());
                }
            }
            for (AccrualEntity replacement : accrualRepository.findAllByReservationId(lockedReservation.getId())) {
                if (!isCurrentAutomaticAccrual(replacement) || replacement.getFolio() != null
                        || replacement.getServiceDate().isBefore(today)) continue;
                Long componentId = replacement.getSourceRateComponent() == null ? null : replacement.getSourceRateComponent().getId();
                Set<Long> matches = foliosByComponent.getOrDefault(componentId, Set.of());
                Long folioId;
                if (matches.size() == 1) {
                    folioId = matches.iterator().next();
                } else if (matches.isEmpty() && affectedFolios.size() == 1
                        && currentAccruals.stream().allMatch(a -> a.getFolio() != null)) {
                    folioId = affectedFolios.keySet().iterator().next();
                } else {
                    throw new ConflictException("Неможливо однозначно визначити Folio для нових нарахувань. Використайте фінансову корекцію.");
                }
                replacement.setFolio(affectedFolios.get(folioId));
                accrualRepository.save(replacement);
            }
            recalculateAffectedFolios(affectedFolios);
        }
    }

    public void reverseAllCharges(Long reservationId) {
        ReservationEntity reservation = reservationRepository.findByIdForUpdate(reservationId)
                .orElseThrow(() -> new NotFoundException("Reservation not found: " + reservationId));
        List<AccrualEntity> active = accrualRepository.findAllByReservationId(reservationId).stream()
                .filter(AccrualEntity::isActive)
                .toList();
        if (active.isEmpty()) return;

        Map<Long, FolioEntity> affectedFolios = lockAndValidateAffectedFolios(active.stream()
                .filter(accrual -> accrual.getFolio() != null).toList());
        validateNoOverpayment(active, affectedFolios);
        active.forEach(accrual -> accrual.setReversed(true));
        accrualRepository.saveAllAndFlush(active);
        recalculateAffectedFolios(affectedFolios);
    }

    private Map<Long, FolioEntity> lockAndValidateAffectedFolios(
            List<AccrualEntity> accruals
    ) {
        Set<Long> folioIds = new LinkedHashSet<>();

        for (AccrualEntity accrual : accruals) {
            if (accrual.getFolio() != null) {
                folioIds.add(accrual.getFolio().getId());
            }
        }

        Map<Long, FolioEntity> affectedFolios = new LinkedHashMap<>();

        folioIds.stream()
                .sorted(Comparator.naturalOrder())
                .forEach(folioId -> {
                    FolioEntity folio = folioRepository
                            .findByIdForUpdate(folioId)
                            .orElseThrow(() ->
                                    new NotFoundException(
                                            "Folio not found: " + folioId
                                    )
                            );

                    if (folio.getStatus() != FolioStatus.OPEN) {
                        throw new ConflictException(
                                "Cannot recalculate reservation charges "
                                        + "because folio " + folioId
                                        + " is closed. "
                                        + "Use administrative correction."
                        );
                    }

                    affectedFolios.put(folioId, folio);
                });

        return affectedFolios;
    }

    private void validateNoOverpayment(
            List<AccrualEntity> accruals,
            Map<Long, FolioEntity> affectedFolios
    ) {
        Map<Long, BigDecimal> reductionsByFolio = new LinkedHashMap<>();

        for (AccrualEntity accrual : accruals) {
            if (accrual.getFolio() == null) {
                continue;
            }

            Long folioId = accrual.getFolio().getId();

            reductionsByFolio.merge(
                    folioId,
                    accrual.getAmount().negate(),
                    BigDecimal::add
            );
        }

        for (Map.Entry<Long, BigDecimal> entry
                : reductionsByFolio.entrySet()) {

            Long folioId = entry.getKey();
            FolioEntity folio = affectedFolios.get(folioId);

            BigDecimal currentTotal = accrualRepository
                    .findAllByFolioId(folioId)
                    .stream()
                    .filter(AccrualEntity::isActive)
                    .map(AccrualEntity::getAmount)
                    .filter(amount -> amount != null)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            BigDecimal projectedTotal = currentTotal.add(
                    entry.getValue()
            );

            if (projectedTotal.compareTo(folio.getPaidAmount()) < 0) {
                throw new ConflictException(
                        "Cannot recalculate reservation charges because "
                                + "it would create an overpayment in folio "
                                + folioId
                                + ". An administrator must resolve "
                                + "the financial difference first."
                );
            }
        }
    }

    private void recalculateAffectedFolios(
            Map<Long, FolioEntity> affectedFolios
    ) {
        for (Map.Entry<Long, FolioEntity> entry
                : affectedFolios.entrySet()) {

            Long folioId = entry.getKey();
            FolioEntity folio = entry.getValue();

            List<AccrualEntity> folioAccruals =
                    accrualRepository.findAllByFolioId(folioId);

            folio.getAccruals().clear();
            folio.getAccruals().addAll(folioAccruals);

            folio.recalculateTotalAmount();

            folioRepository.save(folio);
        }
    }

    private boolean isCurrentAutomaticAccrual(
            AccrualEntity accrual
    ) {
        if (accrual.isReversed() || accrual.getReversalOf() != null) {
            return false;
        }

        if (accrual.getSource() == AccrualSource.AUTOMATIC) {
            return true;
        }

        if (accrual.getSource() == AccrualSource.MANUAL) {
            return false;
        }

        FacilityEntity facility = accrual.getFacility();

        return facility == null
                || facility.isTouristTax();
    }
}
