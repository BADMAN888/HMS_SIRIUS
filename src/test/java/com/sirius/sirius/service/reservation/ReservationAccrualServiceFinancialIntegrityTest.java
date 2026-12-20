package com.sirius.sirius.service.reservation;

import com.sirius.sirius.dto.ReservationRequest;
import com.sirius.sirius.service.billing.FacilityPriceService;
import com.sirius.sirius.service.billing.PriceService;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.FacilityEntity;
import com.sirius.sirius.store.entity.billing.RateEntity;
import com.sirius.sirius.store.entity.billing.ServiceComponentEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.ComponentPriceSource;
import com.sirius.sirius.store.enums.ComponentQuantityBasis;
import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.enums.TaxStatus;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.store.repository.FacilityRepository;
import com.sirius.sirius.store.repository.RateRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.ServiceComponentRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReservationAccrualServiceFinancialIntegrityTest {

    private static final Clock CLOCK = Clock.fixed(
            LocalDateTime.of(2026, 1, 1, 12, 0).toInstant(ZoneOffset.UTC),
            ZoneOffset.UTC
    );

    private final ReservationRepository reservationRepository = mock(ReservationRepository.class);
    private final AccrualRepository accrualRepository = mock(AccrualRepository.class);
    private final FacilityRepository facilityRepository = mock(FacilityRepository.class);
    private final PriceService priceService = mock(PriceService.class);
    private final FacilityPriceService facilityPriceService = mock(FacilityPriceService.class);
    private final ServiceComponentRepository componentRepository =
            mock(ServiceComponentRepository.class);
    private final RateRepository rateRepository = mock(RateRepository.class);
    private final ReservationAccrualService service = new ReservationAccrualService(
            reservationRepository,
            accrualRepository,
            facilityRepository,
            priceService,
            facilityPriceService,
            componentRepository,
            rateRepository,
            CLOCK
    );

    @Test
    void partialStayBillsOnlyNightsFromRequestedStartDate() {
        ReservationEntity reservation = reservation(42L, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 6));
        List<AccrualEntity> persisted = new ArrayList<>();
        stubNightlyComponent(reservation, persisted, "100.00", "1.000");

        service.createFromDate(reservation, LocalDate.of(2026, 12, 3));

        assertThat(persisted).hasSize(3);
        assertThat(persisted)
                .extracting(AccrualEntity::getServiceDate)
                .containsExactly(
                        LocalDate.of(2026, 12, 3),
                        LocalDate.of(2026, 12, 4),
                        LocalDate.of(2026, 12, 5)
                );
        assertThat(persisted)
                .allSatisfy(accrual ->
                        assertThat(accrual.getAmount()).isEqualByComparingTo("100.00"));
    }

    @Test
    void checkInDayIsBilledAndCheckOutDayIsExcluded() {
        ReservationEntity reservation = reservation(42L, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 3));
        List<AccrualEntity> persisted = new ArrayList<>();
        stubNightlyComponent(reservation, persisted, "100.00", "1.000");

        service.createFromDate(reservation, LocalDate.of(2026, 12, 1));

        assertThat(persisted)
                .extracting(AccrualEntity::getServiceDate)
                .containsExactly(
                        LocalDate.of(2026, 12, 1),
                        LocalDate.of(2026, 12, 2)
                );
    }

    @Test
    void startDateOnCheckOutCreatesNoCharges() {
        ReservationEntity reservation = reservation(42L, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 3));
        when(reservationRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(reservation));

        service.createFromDate(reservation, LocalDate.of(2026, 12, 3));

        verify(accrualRepository, never()).saveAll(any());
        verify(accrualRepository, never()).findAllByReservationId(anyLong());
    }

    @Test
    void automaticAccrualRoundsQuantityToThreeAndAmountToTwoDecimals() {
        ReservationEntity reservation = reservation(42L, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 2));
        List<AccrualEntity> persisted = new ArrayList<>();
        stubNightlyComponent(reservation, persisted, "12.34", "1.333");

        service.createFromDate(reservation, LocalDate.of(2026, 12, 1));

        assertThat(persisted).hasSize(1);
        AccrualEntity accrual = persisted.getFirst();
        assertThat(accrual.getQuantity()).isEqualByComparingTo("1.333");
        assertThat(accrual.getUnitPrice()).isEqualByComparingTo("12.34");
        assertThat(accrual.getAmount()).isEqualByComparingTo("16.45");
        assertThat(accrual.getAmount().scale()).isEqualTo(2);
    }

    @Test
    void earlyCheckInChargeIsIdempotentAcrossRepeatedUpdates() {
        ReservationEntity reservation = reservation(42L, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 3));
        List<AccrualEntity> persisted = new ArrayList<>();
        FacilityEntity earlyCheckIn = FacilityEntity.builder()
                .id(30L)
                .hotel(reservation.getRoom().getHotel())
                .name("Ранній заїзд")
                .unit("послуга")
                .type(FacilityType.EARLY_CHECK_IN)
                .active(true)
                .build();

        when(accrualRepository.findAllByReservationId(42L))
                .thenAnswer(invocation -> List.copyOf(persisted));
        when(accrualRepository.save(any(AccrualEntity.class))).thenAnswer(invocation -> {
            AccrualEntity accrual = invocation.getArgument(0);
            persisted.add(accrual);
            return accrual;
        });
        when(facilityRepository.findByHotelIdAndTypeAndActiveTrue(1L, FacilityType.EARLY_CHECK_IN))
                .thenReturn(Optional.of(earlyCheckIn));
        var lodging = FacilityEntity.builder().id(11L).name("Проживання").build();
        var component = ServiceComponentEntity.builder().id(20L).facility(lodging)
                .priceSource(ComponentPriceSource.RATE_PRICE).quantityBasis(ComponentQuantityBasis.PER_NIGHT)
                .multiplier(BigDecimal.ONE).build();
        when(componentRepository.findAllByRateIdAndActiveTrueOrderBySortOrderAscIdAsc(7L))
                .thenReturn(List.of(component));
        when(priceService.getPriceAmountForDate(eq(7L), any(LocalDate.class)))
                .thenReturn(new BigDecimal("100.00"));

        ReservationRequest request = request(true, false, false, false);

        service.addEarlyLateCharges(reservation, request);
        service.addEarlyLateCharges(reservation, request);

        assertThat(persisted).hasSize(1);
        assertThat(persisted.getFirst().getName()).isEqualTo("Ранній заїзд");
        assertThat(persisted.getFirst().getAmount()).isEqualByComparingTo("50.00");
        verify(accrualRepository, times(2)).findAllByReservationId(42L);
        verify(accrualRepository, times(1)).save(any(AccrualEntity.class));
    }

    private void stubNightlyComponent(
            ReservationEntity reservation,
            List<AccrualEntity> persisted,
            String price,
            String multiplier
    ) {
        FacilityEntity facility = FacilityEntity.builder()
                .id(11L)
                .hotel(reservation.getRoom().getHotel())
                .name("Проживання")
                .active(true)
                .build();
        ServiceComponentEntity component = ServiceComponentEntity.builder()
                .id(20L)
                .facility(facility)
                .priceSource(ComponentPriceSource.RATE_PRICE)
                .quantityBasis(ComponentQuantityBasis.PER_NIGHT)
                .multiplier(new BigDecimal(multiplier))
                .active(true)
                .build();

        when(reservationRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(reservation));
        when(accrualRepository.findAllByReservationId(42L))
                .thenAnswer(invocation -> List.copyOf(persisted));
        doAnswer(invocation -> {
            List<AccrualEntity> saved = invocation.getArgument(0);
            persisted.addAll(saved);
            return null;
        }).when(accrualRepository).saveAll(any());
        when(componentRepository.findAllByRateIdAndActiveTrueOrderBySortOrderAscIdAsc(7L))
                .thenReturn(List.of(component));
        when(componentRepository.findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(11L))
                .thenReturn(List.of());
        when(priceService.getPriceAmountForDate(eq(7L), any(LocalDate.class)))
                .thenReturn(new BigDecimal(price));
    }

    private ReservationEntity reservation(Long id, LocalDate checkIn, LocalDate checkOut) {
        HotelEntity hotel = new HotelEntity();
        hotel.setId(1L);
        RoomEntity room = new RoomEntity();
        room.setHotel(hotel);
        RateEntity rate = RateEntity.builder().id(7L).currency("UAH").build();
        ReservationEntity reservation = new ReservationEntity();
        reservation.setId(id);
        reservation.setRoom(room);
        reservation.setRate(rate);
        reservation.setCheckIn(checkIn.atTime(14, 0));
        reservation.setCheckOut(checkOut.atTime(12, 0));
        reservation.setAdults(1);
        reservation.setChildren(0);
        reservation.setTaxStatus(TaxStatus.EXEMPT);
        return reservation;
    }

    private ReservationRequest request(
            boolean earlyCheckIn,
            boolean lateCheckOut,
            boolean earlyExtraNight,
            boolean lateExtraNight
    ) {
        return new ReservationRequest(
                1L,
                7L,
                1L,
                null,
                false,
                Set.of(),
                LocalDateTime.of(2026, 12, 1, 14, 0),
                LocalDateTime.of(2026, 12, 3, 12, 0),
                1,
                0,
                TaxStatus.EXEMPT,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                earlyCheckIn,
                lateCheckOut,
                earlyExtraNight,
                lateExtraNight
        );
    }
}
