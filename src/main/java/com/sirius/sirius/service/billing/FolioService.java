
package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.FolioConsolidateRequest;
import com.sirius.sirius.dto.FolioRequest;
import com.sirius.sirius.dto.FolioPartiesRequest;
import com.sirius.sirius.dto.FolioResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.mappers.FolioMapper;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.CustomerEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.billing.FolioStatusHistoryEntity;
import com.sirius.sirius.store.entity.billing.LegalEntityEntity;
import com.sirius.sirius.store.entity.billing.PaymentEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.FolioStatus;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.store.repository.CustomerRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.FolioStatusHistoryRepository;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.PaymentRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.LegalEntityRepository;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class FolioService {

    private final FolioRepository folioRepository;
    private final HotelRepository hotelRepository;
    private final ReservationRepository reservationRepository;
    private final CustomerRepository customerRepository;
    private final AccrualRepository accrualRepository;
    private final FolioStatusHistoryRepository folioStatusHistoryRepository;
    private final FolioMapper folioMapper;
    private final LegalEntityRepository legalEntityRepository;
    private final PaymentRepository paymentRepository;
    private final HotelAccessService hotelAccess;
    private final Clock clock;
    private final CurrentUser currentUser;

    public FolioResponse create(FolioRequest request) {
        HotelEntity hotel = findHotel(request.hotelId());

        ReservationEntity reservation = request.reservationId() == null
                ? null
                : findReservation(request.reservationId());

        validateReservationHotel(reservation, hotel);

        CustomerEntity recipient = request.recipientId() == null
                ? null
                : findCustomer(request.recipientId());
        validateRecipientInReservation(recipient, reservation);

        CustomerEntity payer = request.payerId() == null
                ? null
                : findCustomer(request.payerId());

        FolioEntity folio = FolioEntity.builder()
                .hotel(hotel)
                .reservation(reservation)
                .recipient(recipient)
                .payer(payer)
                .serviceProvider(request.serviceProviderId() == null
                        ? null
                        : findServiceProvider(hotel, request.serviceProviderId()))
                .status(FolioStatus.OPEN)
                .totalAmount(BigDecimal.ZERO)
                .paidAmount(BigDecimal.ZERO)
                .build();

        return folioMapper.toResponse(folioRepository.save(folio));
    }

    public FolioResponse updateParties(Long folioId, FolioPartiesRequest request) {
        FolioEntity folio = findFolioForUpdate(folioId);
        ensureFolioIsOpen(folio);
        if (folio.getCompany() != null) throw new ConflictException("Реквізити рахунку компанії змінюються у картці компанії");
        CustomerEntity recipient = findCustomer(request.recipientId());
        if (folio.getGroupBooking() != null && request.reservationId() == null) {
            folio.setRecipient(recipient);
            if (request.payerId() != null) {
                folio.setPayer(findCustomer(request.payerId()));
            }
        } else {
            if (request.reservationId() == null) {
                throw new ValidationException("Reservation id is required");
            }
            ReservationEntity reservation = findReservation(request.reservationId());
            validateReservationHotel(reservation, folio.getHotel());
            if (folio.getGroupBooking() == null) {
                validateRecipientInReservation(recipient, reservation);
            }
            folio.getAccruals().forEach(accrual -> accrual.setReservation(reservation));
            folio.setReservation(reservation);
            folio.setRecipient(recipient);
            if (request.payerId() != null) {
                folio.setPayer(findCustomer(request.payerId()));
            }
        }
        folio.setServiceProvider(request.serviceProviderId() == null
                ? null
                : findServiceProvider(folio.getHotel(), request.serviceProviderId()));
        return folioMapper.toResponse(folioRepository.save(folio));
    }

    private LegalEntityEntity findServiceProvider(HotelEntity hotel, Long legalEntityId) {
        if (!legalEntityRepository.existsByIdAndHotels_Id(legalEntityId, hotel.getId())) {
            throw new ConflictException("Постачальник послуг не належить цьому готелю");
        }
        LegalEntityEntity legalEntity = legalEntityRepository.findById(legalEntityId)
                .orElseThrow(() -> new NotFoundException("Юридичну особу не знайдено"));
        if (!legalEntity.isActive()) {
            throw new ConflictException("Постачальник послуг неактивний");
        }
        return legalEntity;
    }

    @Transactional(readOnly = true)
    public FolioResponse getById(Long id) {
        return folioMapper.toResponse(findFolio(id));
    }

    @Transactional(readOnly = true)
    public List<FolioResponse> getAll() {
        Long hotelId = hotelAccess.currentHotelId();
        List<FolioEntity> folios = hotelAccess.isAdmin()
                ? folioRepository.findAll()
                : hotelId == null ? List.of() : folioRepository.findAllByHotelId(hotelId);
        return folios.stream()
                .map(folioMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FolioResponse> getByReservationId(Long reservationId) {
        if (!hotelAccess.canAccessReservation(reservationId)) {
            throw new ForbiddenException("No access to reservation");
        }
        if (!reservationRepository.existsById(reservationId)) {
            throw new NotFoundException(
                    "Reservation with id: " + reservationId + " not found"
            );
        }

        return folioRepository.findAllByReservationId(reservationId)
                .stream()
                .map(folioMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FolioResponse> getByHotelId(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) {
            throw new ForbiddenException("No access to hotel");
        }
        if (!hotelRepository.existsById(hotelId)) {
            throw new NotFoundException(
                    "Hotel with id: " + hotelId + " not found"
            );
        }

        return folioRepository.findAllByHotelId(hotelId)
                .stream()
                .map(folioMapper::toResponse)
                .toList();
    }


    public FolioResponse attachAccruals(
            Long folioId,
            List<Long> accrualIds
    ) {
        FolioEntity folio = findFolioForUpdate(folioId);
        ensureFolioIsOpen(folio);
        if (folio.getCompany() != null) throw new ConflictException("Використайте перенесення в картці компанії");

        if (accrualIds == null || accrualIds.isEmpty()) {
            throw new ValidationException(
                    "At least one accrual must be selected"
            );
        }

        List<Long> uniqueIds = accrualIds.stream()
                .distinct()
                .sorted()
                .toList();

        List<AccrualEntity> accruals = new java.util.ArrayList<>();

        for (Long accrualId : uniqueIds) {
            if (!hotelAccess.canAccessAccrual(accrualId)) {
                throw new ForbiddenException("No access to accrual");
            }
            AccrualEntity accrual = accrualRepository
                    .findByIdForUpdate(accrualId)
                    .orElseThrow(() -> new NotFoundException(
                            "Accrual with id: " + accrualId + " not found"
                    ));

            accruals.add(accrual);
        }

        for (AccrualEntity accrual : accruals) {
            if (accrual.getFolio() != null) {
                throw new ConflictException(
                        "Accrual " + accrual.getId()
                                + " already belongs to a folio"
                );
            }

            if (!accrual.getHotel().getId().equals(folio.getHotel().getId())) {
                throw new ConflictException(
                        "Accrual " + accrual.getId()
                                + " belongs to another hotel"
                );
            }

            accrual.setFolio(folio);
            if (folio.getReservation() != null) {
                accrual.setReservation(folio.getReservation());
            }
            folio.getAccruals().add(accrual);
        }

        folio.recalculateTotalAmount();

        return folioMapper.toResponse(folioRepository.save(folio));
    }


    public FolioResponse close(Long id) {
        FolioEntity folio = findFolioForUpdate(id);

        ensureFolioIsOpen(folio);

        int balanceComparison = folio.getBalance().compareTo(BigDecimal.ZERO);

        if (balanceComparison > 0) {
            throw new ConflictException(
                    "Cannot close a folio with an outstanding balance"
            );
        }

        if (balanceComparison < 0) {
            throw new ConflictException(
                    "Cannot close a folio with an overpayment"
            );
        }

        folio.setStatus(FolioStatus.CLOSED);
        folio.setClosedAt(LocalDateTime.now(clock));

        saveStatusHistory(
                folio,
                FolioStatus.CLOSED,
                "Folio closed"
        );

        return folioMapper.toResponse(folioRepository.save(folio));
    }

    public FolioResponse reopen(Long id, String reason) {
        currentUser.requireAdmin(
                "Authenticated user not found",
                "Only administrators can reopen a folio");

        if (reason == null || reason.isBlank()) {
            throw new ValidationException(
                    "Reason is required to reopen a folio"
            );
        }

        FolioEntity folio = findFolioForUpdate(id);

        if (folio.getStatus() != FolioStatus.CLOSED) {
            throw new ConflictException(
                    "Only a closed folio can be reopened"
            );
        }

        if (folio.getCompany() != null && folioRepository.findFirstByCompanyIdAndHotelIdAndStatusOrderByIdDesc(
                folio.getCompany().getId(), folio.getHotel().getId(), FolioStatus.OPEN).isPresent()) {
            throw new ConflictException("Компанія вже має відкритий рахунок у цьому готелі");
        }
        folio.setStatus(FolioStatus.OPEN);
        folio.setClosedAt(null);

        saveStatusHistory(
                folio,
                FolioStatus.OPEN,
                reason.trim()
        );

        return folioMapper.toResponse(folioRepository.save(folio));
    }

    public void delete(Long id) {
        FolioEntity folio = findFolioForUpdate(id);

        if (!folio.getPayments().isEmpty()
                || !folio.getAccruals().isEmpty()) {
            throw new ConflictException(
                    "A folio with financial records cannot be deleted"
            );
        }

        folioRepository.delete(folio);
    }

    public FolioResponse consolidate(FolioConsolidateRequest request) {
        ReservationEntity reservation = findReservation(request.reservationId());
        HotelEntity hotel = reservation.getRoom().getHotel();

        List<Long> uniqueFolioIds = request.folioIds().stream().distinct().toList();
        List<FolioEntity> sourceFolios = new java.util.ArrayList<>();
        for (Long fid : uniqueFolioIds) {
            FolioEntity folio = findFolioForUpdate(fid);
            ensureFolioIsOpen(folio);
            if (folio.getReservation() == null || !folio.getReservation().getId().equals(reservation.getId())) {
                throw new ConflictException("Рахунок №" + fid + " не належить цьому бронюванню");
            }
            if (folio.getGroupBooking() != null) {
                throw new ConflictException("Рахунок №" + fid + " оплачується групою і об'єднується на вкладці групи");
            }
            sourceFolios.add(folio);
        }

        FolioEntity targetFolio;
        if (request.targetFolioId() != null) {
            targetFolio = findFolioForUpdate(request.targetFolioId());
            ensureFolioIsOpen(targetFolio);
            if (targetFolio.getReservation() == null || !targetFolio.getReservation().getId().equals(reservation.getId())) {
                throw new ConflictException("Цільовий рахунок не належить цьому бронюванню");
            }
            if (targetFolio.getGroupBooking() != null) {
                throw new ConflictException("Цільовий рахунок оплачується групою");
            }
        } else {
            FolioEntity template = sourceFolios.get(0);
            CustomerEntity recipient = request.recipientId() != null
                    ? findCustomer(request.recipientId())
                    : (template.getRecipient() != null ? template.getRecipient() : reservation.getPrimaryGuest());
            validateRecipientInReservation(recipient, reservation);
            CustomerEntity payer = request.payerId() != null
                    ? findCustomer(request.payerId())
                    : (template.getPayer() != null ? template.getPayer() : reservation.getPrimaryGuest());
            LegalEntityEntity provider = request.serviceProviderId() != null
                    ? findServiceProvider(hotel, request.serviceProviderId())
                    : template.getServiceProvider();

            targetFolio = folioRepository.save(FolioEntity.builder()
                    .hotel(hotel)
                    .reservation(reservation)
                    .recipient(recipient)
                    .payer(payer)
                    .serviceProvider(provider)
                    .status(FolioStatus.OPEN)
                    .totalAmount(BigDecimal.ZERO)
                    .paidAmount(BigDecimal.ZERO)
                    .build());
        }

        for (FolioEntity source : sourceFolios) {
            if (source.getId().equals(targetFolio.getId())) {
                continue;
            }
            for (AccrualEntity accrual : new java.util.ArrayList<>(source.getAccruals())) {
                accrual.setFolio(targetFolio);
                if (!targetFolio.getAccruals().contains(accrual)) {
                    targetFolio.getAccruals().add(accrual);
                }
                accrualRepository.save(accrual);
            }
            for (PaymentEntity payment : new java.util.ArrayList<>(source.getPayments())) {
                payment.setFolio(targetFolio);
                if (!targetFolio.getPayments().contains(payment)) {
                    targetFolio.getPayments().add(payment);
                }
                paymentRepository.save(payment);
            }
            source.getAccruals().clear();
            source.getPayments().clear();
            folioStatusHistoryRepository.deleteAllByFolioId(source.getId());
            folioRepository.delete(source);
        }

        if (request.accrualIds() != null && !request.accrualIds().isEmpty()) {
            for (Long accrualId : request.accrualIds().stream().distinct().toList()) {
                AccrualEntity accrual = accrualRepository.findByIdForUpdate(accrualId)
                        .orElseThrow(() -> new NotFoundException("Accrual with id: " + accrualId + " not found"));
                if (!accrual.getHotel().getId().equals(hotel.getId())) {
                    throw new ConflictException("Accrual " + accrualId + " belongs to another hotel");
                }
                if (accrual.getFolio() != null && !accrual.getFolio().getId().equals(targetFolio.getId())) {
                    throw new ConflictException("Accrual " + accrualId + " already belongs to a folio");
                }
                accrual.setFolio(targetFolio);
                accrual.setReservation(reservation);
                if (!targetFolio.getAccruals().contains(accrual)) {
                    targetFolio.getAccruals().add(accrual);
                }
                accrualRepository.save(accrual);
            }
        }

        targetFolio.recalculateTotalAmount();
        BigDecimal paidSum = targetFolio.getPayments().stream()
                .map(PaymentEntity::getAmount)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        targetFolio.setPaidAmount(paidSum);

        return folioMapper.toResponse(folioRepository.save(targetFolio));
    }

    private void saveStatusHistory(
            FolioEntity folio,
            FolioStatus status,
            String reason
    ) {
        UserEntity user = currentUser.get("Authenticated user not found");

        FolioStatusHistoryEntity history =
                FolioStatusHistoryEntity.builder()
                        .folio(folio)
                        .status(status)
                        .reason(reason)
                        .changedBy(user.getEmail())
                        .changedAt(LocalDateTime.now(clock))
                        .build();

        folioStatusHistoryRepository.save(history);
    }

    private FolioEntity findFolio(Long id) {
        if (!hotelAccess.canAccessFolio(id)) {
            throw new ForbiddenException("No access to folio");
        }
        return folioRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Folio with id: " + id + " not found"
                ));
    }

    private FolioEntity findFolioForUpdate(Long id) {
        if (!hotelAccess.canAccessFolio(id)) {
            throw new ForbiddenException("No access to folio");
        }
        return folioRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException(
                        "Folio with id: " + id + " not found"
                ));
    }

    private HotelEntity findHotel(Long id) {
        return hotelRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Hotel with id: " + id + " not found"
                ));
    }

    private ReservationEntity findReservation(Long id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Reservation with id: " + id + " not found"
                ));
    }

    private CustomerEntity findCustomer(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Customer with id: " + id + " not found"
                ));
    }

    private void validateReservationHotel(
            ReservationEntity reservation,
            HotelEntity hotel
    ) {
        if (reservation == null) {
            return;
        }

        if (!reservation.getRoom().getHotel().getId().equals(hotel.getId())) {
            throw new ValidationException(
                    "Reservation belongs to another hotel"
            );
        }
    }

    private void validateRecipientInReservation(
            CustomerEntity recipient,
            ReservationEntity reservation
    ) {
        if (reservation == null || recipient == null) {
            return;
        }
        if (reservation.getGuests().stream()
                .noneMatch(guest -> guest.getId().equals(recipient.getId()))) {
            throw new ValidationException(
                    "Service recipient must be a profile staying in the selected reservation"
            );
        }
    }

    private void ensureFolioIsOpen(FolioEntity folio) {
        if (folio.getStatus() == FolioStatus.CLOSED) {
            throw new ConflictException(
                    "A closed folio cannot be modified"
            );
        }
    }
}
