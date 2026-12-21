package com.sirius.sirius.service.reservation;

import com.sirius.sirius.service.billing.FacilityPriceService;
import com.sirius.sirius.service.billing.PriceService;
import com.sirius.sirius.store.entity.billing.*;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.RoomCategoryEntity;
import com.sirius.sirius.store.enums.*;
import com.sirius.sirius.store.repository.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CompositeRatePlanTest {
    @Test
    void breakfastUsesGuestNightsAndChangesWithDatesAndGuests() {
        var components = mock(ServiceComponentRepository.class);
        var rates = mock(RateRepository.class);
        var assignments = mock(RatePriceListRepository.class);
        var items = mock(PriceListItemRepository.class);
        var hotel = new HotelEntity(); hotel.setId(1L);
        var category = new RoomCategoryEntity(); category.setHotel(hotel);
        var rate = RateEntity.builder().id(1L).currency("UAH").category(category).build();
        var room = FacilityEntity.builder().id(10L).name("Accommodation").type(FacilityType.ACCOMMODATION).build();
        var breakfast = FacilityEntity.builder().id(11L).name("Breakfast").type(FacilityType.BREAKFAST).build();
        var roomComponent = ServiceComponentEntity.builder().id(20L).facility(room)
                .priceSource(ComponentPriceSource.FACILITY_PRICE).quantityBasis(ComponentQuantityBasis.ROOM_NIGHTS)
                .multiplier(BigDecimal.ONE).build();
        var breakfastComponent = ServiceComponentEntity.builder().id(21L).facility(breakfast)
                .priceSource(ComponentPriceSource.FACILITY_PRICE).quantityBasis(ComponentQuantityBasis.GUEST_NIGHTS)
                .multiplier(BigDecimal.ONE).build();
        var list = PriceListEntity.builder().id(30L).build();
        var assignment = RatePriceListEntity.builder().priceList(list).daysOfWeek("1,2,3,4,5,6,7").build();
        when(rates.findById(1L)).thenReturn(Optional.of(rate));
        when(components.findAllByRateIdAndActiveTrueOrderBySortOrderAscIdAsc(1L))
                .thenReturn(List.of(roomComponent, breakfastComponent));
        when(assignments.findApplicablePriceLists(eq(1L), any(LocalDate.class))).thenReturn(List.of(assignment));
        when(items.findByPriceListIdAndFacilityId(30L, 10L))
                .thenReturn(Optional.of(PriceListItemEntity.builder().price(new BigDecimal("1000")).build()));
        when(items.findByPriceListIdAndFacilityId(30L, 11L))
                .thenReturn(Optional.of(PriceListItemEntity.builder().price(new BigDecimal("100")).build()));
        var service = new ReservationAccrualService(mock(ReservationRepository.class), mock(AccrualRepository.class),
                mock(FacilityRepository.class), mock(PriceService.class), mock(FacilityPriceService.class),
                components, rates, Clock.systemUTC(), assignments, items);
        var date = LocalDate.of(2026, 1, 10);
        var quote = service.quote(1L, date, date.plusDays(3), 2, 1);
        assertThat(quote.total()).isEqualByComparingTo("3900");
        assertThat(quote.components().stream().filter(c -> c.facilityId().equals(11L))
                .map(c -> c.quantity()).reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("9");
        assertThat(quote.components()).hasSize(6);
        var changed = service.quote(1L, date, date.plusDays(2), 1, 0);
        assertThat(changed.total()).isEqualByComparingTo("2200");
        assertThat(changed.components()).hasSize(4);
    }

    @Test
    void adultAndChildRulesUseSeparateCounts() {
        assertThat(ComponentQuantityCalculator.quantity(ComponentQuantityBasis.ADULT_NIGHTS, BigDecimal.ONE,
                2, 1, BigDecimal.ONE)).isEqualByComparingTo("2");
        assertThat(ComponentQuantityCalculator.quantity(ComponentQuantityBasis.CHILD_NIGHTS, BigDecimal.ONE,
                2, 1, BigDecimal.ONE)).isEqualByComparingTo("1");
        assertThat(ComponentQuantityCalculator.quantity(ComponentQuantityBasis.CHILDREN, BigDecimal.ONE,
                1, 0, BigDecimal.ONE)).isZero();
        assertThat(ComponentQuantityCalculator.isNightly(ComponentQuantityBasis.GUESTS)).isFalse();
        assertThat(ComponentQuantityCalculator.isNightly(ComponentQuantityBasis.GUEST_NIGHTS)).isTrue();
    }
}
