package com.sirius.sirius.service.reservation;

import com.sirius.sirius.store.entity.billing.FacilityEntity;
import com.sirius.sirius.store.entity.billing.RateEntity;
import com.sirius.sirius.store.entity.billing.ServiceComponentEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.RoomCategoryEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.TaxStatus;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.store.repository.FacilityRepository;
import com.sirius.sirius.store.repository.RateRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.ServiceComponentRepository;
import com.sirius.sirius.store.enums.ComponentPriceSource;
import com.sirius.sirius.store.enums.ComponentQuantityBasis;
import com.sirius.sirius.service.billing.FacilityPriceService;
import com.sirius.sirius.service.billing.PriceService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReservationAccrualServiceCalculationTest {

    @Test
    void quoteExpandsNightlyComponentAndLoadsItsChildrenOnlyOnce() {
        ReservationRepository reservationRepository = mock(ReservationRepository.class);
        AccrualRepository accrualRepository = mock(AccrualRepository.class);
        FacilityRepository facilityRepository = mock(FacilityRepository.class);
        PriceService priceService = mock(PriceService.class);
        FacilityPriceService facilityPriceService = mock(FacilityPriceService.class);
        ServiceComponentRepository componentRepository = mock(ServiceComponentRepository.class);
        RateRepository rateRepository = mock(RateRepository.class);

        HotelEntity hotel = new HotelEntity();
        hotel.setId(1L);
        RoomCategoryEntity category = new RoomCategoryEntity();
        category.setHotel(hotel);
        RateEntity rate = RateEntity.builder().id(7L).currency("UAH").category(category).build();
        FacilityEntity facility = FacilityEntity.builder().id(11L).name("Проживання").build();
        ServiceComponentEntity component = ServiceComponentEntity.builder()
                .id(20L).facility(facility).priceSource(ComponentPriceSource.RATE_PRICE)
                .quantityBasis(ComponentQuantityBasis.PER_NIGHT).multiplier(BigDecimal.ONE)
                .active(true).build();

        when(rateRepository.findById(7L)).thenReturn(Optional.of(rate));
        when(componentRepository.findAllByRateIdAndActiveTrueOrderBySortOrderAscIdAsc(7L))
                .thenReturn(List.of(component));
        when(componentRepository.findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(11L))
                .thenReturn(List.of());
        when(priceService.getPriceAmountForDate(eq(7L), any(LocalDate.class)))
                .thenReturn(new BigDecimal("125.50"));

        ReservationAccrualService service = new ReservationAccrualService(
                reservationRepository, accrualRepository, facilityRepository, priceService,
                facilityPriceService, componentRepository, rateRepository, Clock.systemUTC());

        var quote = service.quote(7L, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 4), 2, 0);

        assertThat(quote.total()).isEqualByComparingTo("376.50");
        assertThat(quote.components()).hasSize(3);
        assertThat(quote.components()).allSatisfy(item ->
                assertThat(item.quantity()).isEqualByComparingTo("1.000"));
        verify(componentRepository).findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(11L);
    }

    @Test
    void repeatedAutomaticAccrualForSamePeriodIsRejected() {
        ReservationRepository reservationRepository = mock(ReservationRepository.class);
        AccrualRepository accrualRepository = mock(AccrualRepository.class);
        FacilityRepository facilityRepository = mock(FacilityRepository.class);
        PriceService priceService = mock(PriceService.class);
        FacilityPriceService facilityPriceService = mock(FacilityPriceService.class);
        ServiceComponentRepository componentRepository = mock(ServiceComponentRepository.class);
        RateRepository rateRepository = mock(RateRepository.class);

        HotelEntity hotel = new HotelEntity();
        hotel.setId(1L);
        RoomEntity room = new RoomEntity();
        room.setHotel(hotel);
        RateEntity rate = RateEntity.builder().id(7L).currency("UAH").build();
        ReservationEntity reservation = new ReservationEntity();
        reservation.setId(42L);
        reservation.setRoom(room);
        reservation.setRate(rate);
        reservation.setCheckIn(LocalDate.of(2026, 12, 1).atStartOfDay());
        reservation.setCheckOut(LocalDate.of(2026, 12, 3).atStartOfDay());
        reservation.setAdults(1);
        reservation.setChildren(0);
        reservation.setTaxStatus(TaxStatus.EXEMPT);

        FacilityEntity facility = FacilityEntity.builder().id(11L).name("Проживання").build();
        ServiceComponentEntity component = ServiceComponentEntity.builder()
                .id(20L).facility(facility).priceSource(ComponentPriceSource.RATE_PRICE)
                .quantityBasis(ComponentQuantityBasis.PER_NIGHT).multiplier(BigDecimal.ONE)
                .active(true).build();
        List<com.sirius.sirius.store.entity.billing.AccrualEntity> persisted = new ArrayList<>();

        when(reservationRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(reservation));
        when(accrualRepository.findAllByReservationId(42L)).thenAnswer(call -> List.copyOf(persisted));
        doAnswer(call -> {
            persisted.addAll(call.getArgument(0));
            return null;
        }).when(accrualRepository).saveAll(any());
        when(componentRepository.findAllByRateIdAndActiveTrueOrderBySortOrderAscIdAsc(7L))
                .thenReturn(List.of(component));
        when(componentRepository.findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(11L))
                .thenReturn(List.of());
        when(priceService.getPriceAmountForDate(eq(7L), any(LocalDate.class)))
                .thenReturn(new BigDecimal("100.00"));

        ReservationAccrualService service = new ReservationAccrualService(
                reservationRepository, accrualRepository, facilityRepository, priceService,
                facilityPriceService, componentRepository, rateRepository, Clock.systemUTC());

        service.createFromDate(reservation, LocalDate.of(2026, 12, 1));

        assertThat(persisted).hasSize(2);
        assertThatThrownBy(() -> service.createFromDate(reservation, LocalDate.of(2026, 12, 1)))
                .isInstanceOf(com.sirius.sirius.exception.ConflictException.class);
        assertThat(persisted).hasSize(2);
    }
}
