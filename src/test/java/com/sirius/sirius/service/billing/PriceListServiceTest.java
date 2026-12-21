package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.ClonePriceListRequest;
import com.sirius.sirius.dto.PriceListItemRequest;
import com.sirius.sirius.dto.PriceListRequest;
import com.sirius.sirius.dto.RatePriceListRequest;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.FacilityEntity;
import com.sirius.sirius.store.entity.billing.PriceListEntity;
import com.sirius.sirius.store.entity.billing.PriceListItemEntity;
import com.sirius.sirius.store.entity.billing.RateEntity;
import com.sirius.sirius.store.entity.billing.RatePriceListEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.RoomCategoryEntity;
import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PriceListServiceTest {

    private PriceListRepository priceListRepository;
    private PriceListItemRepository priceListItemRepository;
    private RatePriceListRepository ratePriceListRepository;
    private PriceRepository priceRepository;
    private HotelRepository hotelRepository;
    private FacilityRepository facilityRepository;
    private RateRepository rateRepository;
    private HotelAccessService hotelAccess;
    private PriceListService service;

    @BeforeEach
    void setUp() {
        priceListRepository = mock(PriceListRepository.class);
        priceListItemRepository = mock(PriceListItemRepository.class);
        ratePriceListRepository = mock(RatePriceListRepository.class);
        priceRepository = mock(PriceRepository.class);
        hotelRepository = mock(HotelRepository.class);
        facilityRepository = mock(FacilityRepository.class);
        rateRepository = mock(RateRepository.class);
        hotelAccess = mock(HotelAccessService.class);

        service = new PriceListService(
                priceListRepository,
                priceListItemRepository,
                ratePriceListRepository,
                priceRepository,
                hotelRepository,
                facilityRepository,
                rateRepository,
                hotelAccess,
                mock(PriceService.class)
        );
    }

    @Test
    void createRejectsDuplicateNameWithinSameHotel() {
        HotelEntity hotel = new HotelEntity();
        hotel.setId(1L);
        when(hotelAccess.canAccessHotel(1L)).thenReturn(true);
        when(hotelRepository.findById(1L)).thenReturn(Optional.of(hotel));
        when(priceListRepository.existsByHotelIdAndName(1L, "Літній")).thenReturn(true);

        assertThatThrownBy(() -> service.create(
                new PriceListRequest(1L, "Літній", "Сезон", "UAH", true)
        )).isInstanceOf(ConflictException.class);
    }

    @Test
    void upsertItemRejectsFacilityFromDifferentHotel() {
        HotelEntity h1 = new HotelEntity();
        h1.setId(1L);
        HotelEntity h2 = new HotelEntity();
        h2.setId(2L);
        PriceListEntity pl = PriceListEntity.builder()
                .id(10L).hotel(h1).name("Літній").currency("UAH")
                .basePrice(new BigDecimal("2500.00")).active(true).build();
        FacilityEntity foreignFacility = FacilityEntity.builder()
                .id(20L).hotel(h2).name("Сніданок").unit("шт.")
                .type(FacilityType.BREAKFAST).active(true).build();

        when(hotelAccess.canAccessHotel(1L)).thenReturn(true);
        when(priceListRepository.findById(10L)).thenReturn(Optional.of(pl));
        when(facilityRepository.findById(20L)).thenReturn(Optional.of(foreignFacility));

        assertThatThrownBy(() -> service.upsertItem(10L, new PriceListItemRequest(20L, new BigDecimal("350.00"))))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void assignToRateRejectsOverlappingPeriodsWithSamePriorityAndOverlappingDays() {
        HotelEntity hotel = new HotelEntity();
        hotel.setId(1L);
        RoomCategoryEntity category = new RoomCategoryEntity();
        category.setHotel(hotel);
        RateEntity rate = RateEntity.builder().id(5L).category(category).name("Standard").currency("UAH").active(true).build();
        PriceListEntity pl = PriceListEntity.builder()
                .id(10L).hotel(hotel).name("Літній").currency("UAH")
                .basePrice(new BigDecimal("2500.00")).active(true).build();

        RatePriceListEntity existing = RatePriceListEntity.builder()
                .id(1L).rate(rate).priceList(pl)
                .validFrom(LocalDate.of(2026, 7, 1)).validTo(LocalDate.of(2026, 7, 31))
                .priority(0).daysOfWeek("1,2,3,4").build();

        when(hotelAccess.canAccessHotel(1L)).thenReturn(true);
        when(rateRepository.findById(5L)).thenReturn(Optional.of(rate));
        when(priceListRepository.findById(10L)).thenReturn(Optional.of(pl));
        when(ratePriceListRepository.findAllByRateIdOrderByValidFromDesc(5L)).thenReturn(List.of(existing));

        assertThatThrownBy(() -> service.assignToRate(
                5L,
                new RatePriceListRequest(10L, LocalDate.of(2026, 7, 10), LocalDate.of(2026, 7, 20), 0, List.of(4, 5))
        )).isInstanceOf(ConflictException.class);
    }

    @Test
    void assignToRateAllowsSameDatesForDifferentDaysOfWeekOrHigherPriority() {
        HotelEntity hotel = new HotelEntity();
        hotel.setId(1L);
        RoomCategoryEntity category = new RoomCategoryEntity();
        category.setHotel(hotel);
        RateEntity rate = RateEntity.builder().id(5L).category(category).name("Standard").currency("UAH").active(true).build();
        PriceListEntity pl = PriceListEntity.builder()
                .id(10L).hotel(hotel).name("Вікенд").currency("UAH")
                .basePrice(new BigDecimal("3000.00")).active(true).build();

        RatePriceListEntity weekdayExisting = RatePriceListEntity.builder()
                .id(1L).rate(rate).priceList(pl)
                .validFrom(LocalDate.of(2026, 7, 1)).validTo(LocalDate.of(2026, 7, 31))
                .priority(0).daysOfWeek("1,2,3,4").build();

        when(hotelAccess.canAccessHotel(1L)).thenReturn(true);
        when(rateRepository.findById(5L)).thenReturn(Optional.of(rate));
        when(priceListRepository.findById(10L)).thenReturn(Optional.of(pl));
        when(ratePriceListRepository.findAllByRateIdOrderByValidFromDesc(5L)).thenReturn(List.of(weekdayExisting));
        when(priceListItemRepository.countByPriceListId(10L)).thenReturn(2L);
        when(ratePriceListRepository.save(any())).thenAnswer(inv -> {
            RatePriceListEntity e = inv.getArgument(0);
            e.setId(99L);
            return e;
        });

        var res = service.assignToRate(
                5L,
                new RatePriceListRequest(10L, LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31), 0, List.of(5, 6, 7))
        );

        assertThat(res.id()).isEqualTo(99L);
        assertThat(res.daysOfWeek()).containsExactly(5, 6, 7);
    }

    @Test
    void clonePriceListAppliesPercentDeltaAndRounding() {
        HotelEntity hotel = new HotelEntity();
        hotel.setId(1L);
        PriceListEntity source = PriceListEntity.builder()
                .id(10L).hotel(hotel).name("Базовий").currency("UAH")
                .basePrice(new BigDecimal("1000.00")).active(true).build();
        FacilityEntity breakfast = FacilityEntity.builder()
                .id(20L).hotel(hotel).name("Сніданок").unit("шт.")
                .type(FacilityType.BREAKFAST).active(true).build();
        PriceListItemEntity item = PriceListItemEntity.builder()
                .id(1L).priceList(source).facility(breakfast).price(new BigDecimal("210.00")).build();

        when(hotelAccess.canAccessHotel(1L)).thenReturn(true);
        when(priceListRepository.findById(10L)).thenReturn(Optional.of(source));
        when(priceListRepository.existsByHotelIdAndName(1L, "Високий сезон")).thenReturn(false);
        when(priceListRepository.save(any())).thenAnswer(inv -> {
            PriceListEntity e = inv.getArgument(0);
            e.setId(11L);
            return e;
        });
        when(priceListItemRepository.findAllByPriceListIdOrderByIdAsc(10L)).thenReturn(List.of(item));

        var cloned = service.clonePriceList(
                10L,
                new ClonePriceListRequest("Високий сезон", new BigDecimal("15"), null, 50)
        );

        // 1000 * 1.15 = 1150 -> rounded to 50 = 1150.00
        assertThat(cloned.id()).isEqualTo(11L);
        assertThat(cloned.basePrice()).isEqualByComparingTo("1150.00");
    }
    @Test
    void adjustPricesRejectsNegativeResult() {
        HotelEntity hotel = new HotelEntity();
        hotel.setId(1L);
        PriceListEntity pl = PriceListEntity.builder()
                .id(10L).hotel(hotel).name("Base").currency("UAH")
                .basePrice(new BigDecimal("100.00")).active(true).build();
        when(hotelAccess.canAccessHotel(1L)).thenReturn(true);
        when(priceListRepository.findById(10L)).thenReturn(Optional.of(pl));

        assertThatThrownBy(() -> service.adjustPrices(10L,
                new com.sirius.sirius.dto.AdjustPriceListRequest(null, new BigDecimal("-200.00"), null, true, false)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void clonePriceListRequiresHotelAccess() {
        when(hotelAccess.canAccessHotel(1L)).thenReturn(false);
        HotelEntity hotel = new HotelEntity();
        hotel.setId(1L);
        PriceListEntity source = PriceListEntity.builder()
                .id(10L).hotel(hotel).name("Src").currency("UAH")
                .basePrice(new BigDecimal("1000.00")).active(true).build();
        when(priceListRepository.findById(10L)).thenReturn(Optional.of(source));

        assertThatThrownBy(() -> service.clonePriceList(10L, new ClonePriceListRequest("Copy", null, null, null)))
                .isInstanceOf(com.sirius.sirius.exception.ForbiddenException.class);
    }
}
