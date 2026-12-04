package com.sirius.sirius.service.reservation;

import com.sirius.sirius.dto.RateQuoteResponse;
import com.sirius.sirius.service.billing.FacilityPriceService;
import com.sirius.sirius.service.billing.PriceService;
import com.sirius.sirius.store.entity.billing.*;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.RoomCategoryEntity;
import com.sirius.sirius.store.enums.ComponentPriceSource;
import com.sirius.sirius.store.enums.ComponentQuantityBasis;
import com.sirius.sirius.store.repository.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReservationAccrualServicePriceListTest {

    @Test
    void quoteUsesDateSpecificPriceListsAndSkipsServicesAbsentFromPriceList() {
        ReservationRepository reservationRepository = mock(ReservationRepository.class);
        AccrualRepository accrualRepository = mock(AccrualRepository.class);
        FacilityRepository facilityRepository = mock(FacilityRepository.class);
        PriceService priceService = mock(PriceService.class);
        FacilityPriceService facilityPriceService = mock(FacilityPriceService.class);
        ServiceComponentRepository componentRepository = mock(ServiceComponentRepository.class);
        RateRepository rateRepository = mock(RateRepository.class);
        RatePriceListRepository ratePriceListRepository = mock(RatePriceListRepository.class);
        PriceListItemRepository priceListItemRepository = mock(PriceListItemRepository.class);

        Clock clock = Clock.fixed(Instant.parse("2026-06-30T10:00:00Z"), ZoneOffset.UTC);
        ReservationAccrualService service = new ReservationAccrualService(
                reservationRepository,
                accrualRepository,
                facilityRepository,
                priceService,
                facilityPriceService,
                componentRepository,
                rateRepository,
                clock,
                ratePriceListRepository,
                priceListItemRepository
        );

        HotelEntity hotel = new HotelEntity();
        hotel.setId(1L);
        RoomCategoryEntity category = new RoomCategoryEntity();
        category.setHotel(hotel);
        RateEntity rate = RateEntity.builder().id(7L).currency("UAH").category(category).build();

        FacilityEntity roomFacility = FacilityEntity.builder().id(11L).name("Проживання").build();
        FacilityEntity breakfastFacility = FacilityEntity.builder().id(12L).name("Сніданок").build();
        FacilityEntity spaFacility = FacilityEntity.builder().id(13L).name("SPA").build();

        ServiceComponentEntity roomComp = ServiceComponentEntity.builder()
                .id(20L).facility(roomFacility).priceSource(ComponentPriceSource.RATE_PRICE)
                .quantityBasis(ComponentQuantityBasis.PER_NIGHT).multiplier(BigDecimal.ONE)
                .included(true).active(true).build();
        ServiceComponentEntity breakfastComp = ServiceComponentEntity.builder()
                .id(21L).facility(breakfastFacility).priceSource(ComponentPriceSource.FACILITY_PRICE)
                .quantityBasis(ComponentQuantityBasis.PER_NIGHT).multiplier(BigDecimal.ONE)
                .included(true).active(true).build();
        ServiceComponentEntity spaComp = ServiceComponentEntity.builder()
                .id(22L).facility(spaFacility).priceSource(ComponentPriceSource.FACILITY_PRICE)
                .quantityBasis(ComponentQuantityBasis.PER_NIGHT).multiplier(BigDecimal.ONE)
                .included(false).active(true).build();

        PriceListEntity juneList = PriceListEntity.builder()
                .id(100L).hotel(hotel).name("Червень").currency("UAH")
                .basePrice(new BigDecimal("1000.00")).active(true).build();
        PriceListEntity julyList = PriceListEntity.builder()
                .id(101L).hotel(hotel).name("Липень").currency("UAH")
                .basePrice(new BigDecimal("1500.00")).active(true).build();

        RatePriceListEntity juneAssign = RatePriceListEntity.builder()
                .id(1L).rate(rate).priceList(juneList)
                .validFrom(LocalDate.of(2026, 6, 1)).validTo(LocalDate.of(2026, 6, 30)).build();
        RatePriceListEntity julyAssign = RatePriceListEntity.builder()
                .id(2L).rate(rate).priceList(julyList)
                .validFrom(LocalDate.of(2026, 7, 1)).validTo(LocalDate.of(2026, 7, 31)).build();

        when(rateRepository.findById(7L)).thenReturn(Optional.of(rate));
        when(componentRepository.findAllByRateIdAndActiveTrueOrderBySortOrderAscIdAsc(7L))
                .thenReturn(List.of(roomComp, breakfastComp, spaComp));
        when(ratePriceListRepository.findApplicablePriceLists(7L, LocalDate.of(2026, 6, 30)))
                .thenReturn(List.of(juneAssign));
        when(ratePriceListRepository.findApplicablePriceLists(7L, LocalDate.of(2026, 7, 1)))
                .thenReturn(List.of(julyAssign));

        // June: Breakfast = 200, SPA is NOT in June price list
        when(priceListItemRepository.findByPriceListIdAndFacilityId(100L, 12L))
                .thenReturn(Optional.of(PriceListItemEntity.builder().price(new BigDecimal("200.00")).build()));
        when(priceListItemRepository.findByPriceListIdAndFacilityId(100L, 13L))
                .thenReturn(Optional.empty());

        // July: Breakfast = 250, SPA = 500
        when(priceListItemRepository.findByPriceListIdAndFacilityId(101L, 12L))
                .thenReturn(Optional.of(PriceListItemEntity.builder().price(new BigDecimal("250.00")).build()));
        when(priceListItemRepository.findByPriceListIdAndFacilityId(101L, 13L))
                .thenReturn(Optional.of(PriceListItemEntity.builder().price(new BigDecimal("500.00")).build()));

        RateQuoteResponse quote = service.quote(
                7L,
                LocalDate.of(2026, 6, 30),
                LocalDate.of(2026, 7, 2),
                2,
                0
        );

        // June 30: 1000 + 200 = 1200 (no SPA)
        // July 1: 1500 + 250 + 500 = 2250
        // Total = 3450.00
        assertThat(quote.nights()).isEqualTo(2);
        assertThat(quote.total()).isEqualByComparingTo("3450.00");
        assertThat(quote.components()).hasSize(5);
    }
}
