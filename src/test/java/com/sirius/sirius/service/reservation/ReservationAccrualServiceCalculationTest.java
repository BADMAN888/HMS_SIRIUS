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
import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.entity.billing.PriceListEntity;
import com.sirius.sirius.store.entity.billing.PriceListItemEntity;
import com.sirius.sirius.store.entity.billing.RatePriceListEntity;
import com.sirius.sirius.store.repository.PriceListItemRepository;
import com.sirius.sirius.store.repository.RatePriceListRepository;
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
    void quoteChargesTaxOnlyWhenConfiguredAndMatchingTheGuestStatus() {
        var reservations = mock(ReservationRepository.class);
        var accruals = mock(AccrualRepository.class);
        var facilities = mock(FacilityRepository.class);
        var prices = mock(PriceService.class);
        var facilityPrices = mock(FacilityPriceService.class);
        var components = mock(ServiceComponentRepository.class);
        var rates = mock(RateRepository.class);
        var hotel = new HotelEntity();
        hotel.setId(1L);
        var category = new RoomCategoryEntity();
        category.setHotel(hotel);
        var rate = RateEntity.builder().id(7L).currency("UAH").category(category).build();
        var lodging = FacilityEntity.builder().id(11L).name("Проживання").build();
        var tax = FacilityEntity.builder().id(12L).name("Збір").type(FacilityType.TOURIST_TAX)
                .taxStatus(TaxStatus.RESIDENT).build();
        var lodgingComponent = ServiceComponentEntity.builder().id(20L).facility(lodging)
                .priceSource(ComponentPriceSource.RATE_PRICE).quantityBasis(ComponentQuantityBasis.PER_NIGHT)
                .multiplier(BigDecimal.ONE).build();
        var taxComponent = ServiceComponentEntity.builder().id(21L).facility(tax)
                .priceSource(ComponentPriceSource.FACILITY_PRICE).quantityBasis(ComponentQuantityBasis.PER_GUEST_PER_NIGHT)
                .multiplier(BigDecimal.ONE).build();
        when(rates.findById(7L)).thenReturn(Optional.of(rate));
        when(components.findAllByRateIdAndActiveTrueOrderBySortOrderAscIdAsc(7L))
                .thenReturn(List.of(lodgingComponent, taxComponent));
        when(prices.getPriceAmountForDate(eq(7L), any(LocalDate.class))).thenReturn(new BigDecimal("1000"));
        var assignments = mock(RatePriceListRepository.class);
        var items = mock(PriceListItemRepository.class);
        var list = PriceListEntity.builder().id(30L).basePrice(new BigDecimal("1000")).build();
        var assignment = RatePriceListEntity.builder().priceList(list).daysOfWeek("1,2,3,4,5,6,7").build();
        when(assignments.findApplicablePriceLists(eq(7L), any(LocalDate.class))).thenReturn(List.of(assignment));
        when(items.findByPriceListIdAndFacilityId(30L, 12L))
                .thenReturn(Optional.of(PriceListItemEntity.builder().price(new BigDecimal("25")).build()));
        var service = new ReservationAccrualService(reservations, accruals, facilities, prices,
                facilityPrices, components, rates, Clock.systemUTC(), assignments, items);
        var from = LocalDate.of(2026, 12, 1);
        var to = from.plusDays(2);

        assertThat(service.quote(7L, from, to, 2, 0, TaxStatus.RESIDENT).total()).isEqualByComparingTo("2100");
        assertThat(service.quote(7L, from, to, 2, 0, TaxStatus.EXEMPT).total()).isEqualByComparingTo("2000");
        assertThat(service.quote(7L, from, to, 2, 0, TaxStatus.NON_RESIDENT).total()).isEqualByComparingTo("2000");
        when(components.findAllByRateIdAndActiveTrueOrderBySortOrderAscIdAsc(7L))
                .thenReturn(List.of(lodgingComponent));
        assertThat(service.quote(7L, from, to, 2, 0, TaxStatus.RESIDENT).total()).isEqualByComparingTo("2000");
    }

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
