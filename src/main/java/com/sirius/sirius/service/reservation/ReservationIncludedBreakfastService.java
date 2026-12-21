package com.sirius.sirius.service.reservation;

import com.sirius.sirius.dto.ReservationIncludedBreakfastResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.entity.reservation.ReservationIncludedBreakfastEntity;
import com.sirius.sirius.store.entity.billing.ServiceComponentEntity;
import com.sirius.sirius.store.enums.ComponentQuantityBasis;
import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.repository.ReservationIncludedBreakfastRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.ServiceComponentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class ReservationIncludedBreakfastService {

    private final ReservationIncludedBreakfastRepository repository;
    private final Clock clock;
    private final ReservationRepository reservationRepository;
    private final ServiceComponentRepository componentRepository;
    private final ReservationHistoryService historyService;
    private final HotelAccessService hotelAccess;

    public void synchronize(ReservationEntity reservation) {
        LocalDate today = LocalDate.now(clock);

        List<ReservationIncludedBreakfastEntity> existing =
                repository.findAllByReservationIdOrderByServiceDateAsc(
                        reservation.getId()
                );

        Map<LocalDate, Integer> breakfastsByDate = includedBreakfastsByDate(reservation);
        Set<LocalDate> reservationDates = breakfastsByDate.keySet();

        for (ReservationIncludedBreakfastEntity breakfast : existing) {
            LocalDate serviceDate = breakfast.getServiceDate();

            if (serviceDate.isBefore(today)) {
                continue;
            }

            if (!reservationDates.contains(serviceDate)) {
                breakfast.setCancelled(true);
                continue;
            }

            breakfast.setQuantity(Math.max(breakfastsByDate.get(serviceDate), breakfast.getServedQuantity()));

            breakfast.setCancelled(false);
        }

        if (reservationDates.isEmpty()) {
            return;
        }

        Set<LocalDate> existingDates = existing.stream()
                .map(ReservationIncludedBreakfastEntity::getServiceDate)
                .collect(Collectors.toSet());

        for (LocalDate serviceDate : reservationDates) {
            if (serviceDate.isBefore(today)
                    || existingDates.contains(serviceDate)) {
                continue;
            }

            repository.save(
                    ReservationIncludedBreakfastEntity.builder()
                            .reservation(reservation)
                            .serviceDate(serviceDate)
                            .quantity(breakfastsByDate.get(serviceDate))
                            .servedQuantity(0)
                            .cancelled(false)
                            .build()
            );
        }
    }

    @Transactional(readOnly = true)
    public List<ReservationIncludedBreakfastResponse> getAll(
            Long reservationId
    ) {
        if (!hotelAccess.canAccessReservation(reservationId)) {
            throw new ForbiddenException("No access to reservation");
        }
        reservationRepository.findById(reservationId)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Reservation with id: "
                                        + reservationId + " not found"
                        )
                );

        return repository
                .findAllByReservationIdOrderByServiceDateAsc(reservationId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public ReservationIncludedBreakfastResponse updateServedQuantity(
            Long reservationId,
            Long breakfastId,
            Integer servedQuantity
    ) {
        if (!hotelAccess.canAccessReservation(reservationId)) {
            throw new ForbiddenException("No access to reservation");
        }
        ReservationIncludedBreakfastEntity breakfast =
                repository.findByIdAndReservationIdForUpdate(
                                breakfastId,
                                reservationId
                        )
                        .orElseThrow(() ->
                                new NotFoundException(
                                        "Included breakfast with id: "
                                                + breakfastId + " not found"
                                )
                        );

        if (breakfast.isCancelled()) {
            throw new ConflictException(
                    "Cannot update a cancelled breakfast"
            );
        }

        if (servedQuantity == null || servedQuantity < 0) {
            throw new ValidationException(
                    "Served quantity cannot be negative or null"
            );
        }

        if (servedQuantity > breakfast.getQuantity()) {
            throw new ValidationException(
                    "Served quantity cannot exceed included quantity"
            );
        }

        Integer oldServedQuantity = breakfast.getServedQuantity();
        breakfast.setServedQuantity(servedQuantity);
        historyService.record(breakfast.getReservation(), "UPDATED", "breakfastServed:" + breakfast.getServiceDate(), oldServedQuantity, servedQuantity);

        return toResponse(breakfast);
    }

    private Set<LocalDate> getServiceDates(
            ReservationEntity reservation
    ) {
        LocalDate checkIn = reservation.getCheckIn().toLocalDate();
        LocalDate checkOut = reservation.getCheckOut().toLocalDate();

        return checkIn.datesUntil(checkOut)
                .collect(Collectors.toSet());
    }

    private Map<LocalDate, Integer> includedBreakfastsByDate(ReservationEntity reservation) {
        Set<LocalDate> dates = getServiceDates(reservation);
        Map<LocalDate, Integer> quantities = new HashMap<>();
        List<ServiceComponentEntity> components = componentRepository
                .findAllByRateIdAndActiveTrueOrderBySortOrderAscIdAsc(reservation.getRate().getId());
        for (ServiceComponentEntity component : components) {
            for (LocalDate date : dates) {
                collectBreakfasts(component, new HashSet<>(), quantities, date,
                        reservation.getCheckIn().toLocalDate(), reservation, BigDecimal.ONE);
            }
        }
        return quantities;
    }

    private void collectBreakfasts(
            ServiceComponentEntity component,
            Set<Long> path,
            Map<LocalDate, Integer> quantities,
            LocalDate date,
            LocalDate firstDate,
            ReservationEntity reservation,
            BigDecimal parentQuantity
    ) {
        if (!component.isIncluded() || (!ComponentQuantityCalculator.isNightly(component.getQuantityBasis()) && !date.equals(firstDate))) {
            return;
        }
        BigDecimal quantity = ComponentQuantityCalculator.quantity(component.getQuantityBasis(), component.getMultiplier(),
                reservation.getAdults(), reservation.getChildren(), parentQuantity);
        Long facilityId = component.getFacility().getId();
        if (!path.add(facilityId)) {
            throw new ConflictException("Cycle in included service package");
        }
        if (component.getFacility().getType() == FacilityType.BREAKFAST && quantity.signum() > 0) {
            try {
                quantities.merge(date, quantity.intValueExact(), Math::addExact);
            } catch (ArithmeticException exception) {
                throw new ValidationException("Кількість включених сніданків має бути цілим числом");
            }
        }
        for (ServiceComponentEntity child : componentRepository
                .findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(facilityId)) {
            collectBreakfasts(child, new HashSet<>(path), quantities, date, firstDate, reservation, quantity);
        }
    }

    private ReservationIncludedBreakfastResponse toResponse(
            ReservationIncludedBreakfastEntity entity
    ) {
        return new ReservationIncludedBreakfastResponse(
                entity.getId(),
                entity.getReservation().getId(),
                entity.getServiceDate(),
                entity.getQuantity(),
                entity.getServedQuantity(),
                entity.getQuantity() - entity.getServedQuantity(),
                entity.isCancelled()
        );
    }

    public void cancelRemaining(Long reservationId) {
        LocalDate today = LocalDate.now(clock);

        List<ReservationIncludedBreakfastEntity> breakfasts =
                repository.findAllByReservationIdOrderByServiceDateAsc(
                        reservationId
                );

        for (ReservationIncludedBreakfastEntity breakfast : breakfasts) {
            if (!breakfast.getServiceDate().isBefore(today)) {
                breakfast.setCancelled(true);
            }
        }
    }
}
