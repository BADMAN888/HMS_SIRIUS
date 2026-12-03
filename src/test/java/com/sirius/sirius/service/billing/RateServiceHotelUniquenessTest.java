package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.RateRequest;
import com.sirius.sirius.dto.RateResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.mappers.RateMapper;
import com.sirius.sirius.store.entity.billing.RateEntity;
import com.sirius.sirius.store.entity.hotel.RoomCategoryEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.repository.RateRepository;
import com.sirius.sirius.store.repository.RoomCategoryRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RateServiceHotelUniquenessTest {

    @Test
    void sameRateNameIsAllowedInDifferentCategoriesButRejectedWithinOneCategory() {
        RateRepository rates = mock(RateRepository.class);
        RoomCategoryRepository categories = mock(RoomCategoryRepository.class);
        RateMapper mapper = mock(RateMapper.class);
        PriceService prices = mock(PriceService.class);
        com.sirius.sirius.security.HotelAccessService hotelAccess = mock(com.sirius.sirius.security.HotelAccessService.class);
        RateService service = new RateService(rates, categories, mapper, prices, hotelAccess);
        RoomCategoryEntity categoryA = category(100L);
        RoomCategoryEntity categoryB = category(200L);
        when(hotelAccess.canAccessHotel(1L)).thenReturn(true);
        when(hotelAccess.isAdmin()).thenReturn(true);
        when(categories.findById(100L)).thenReturn(Optional.of(categoryA));
        when(categories.findById(200L)).thenReturn(Optional.of(categoryB));
        when(rates.existsByCategory_IdAndName(100L, "BAR")).thenReturn(true);
        when(rates.existsByCategory_IdAndName(200L, "BAR")).thenReturn(false);
        RateEntity entity = new RateEntity();
        entity.setId(5L);
        entity.setName("BAR");
        when(mapper.toEntity(any())).thenReturn(entity);
        when(rates.save(any())).thenAnswer(call -> call.getArgument(0));
        when(mapper.toResponse(entity)).thenReturn(new RateResponse(5L, "BAR", null, "UAH", 200L, null, true));
        when(prices.getCurrentPrice(5L)).thenReturn(Optional.empty());

        assertThrows(ConflictException.class, () -> service.create(request(100L)));
        assertNotNull(service.create(request(200L)));

        verify(rates).existsByCategory_IdAndName(100L, "BAR");
        verify(rates).existsByCategory_IdAndName(200L, "BAR");
    }

    private RoomCategoryEntity category(Long id) {
        RoomCategoryEntity category = new RoomCategoryEntity();
        category.setId(id);
        HotelEntity hotel = new HotelEntity();
        hotel.setId(1L);
        category.setHotel(hotel);
        return category;
    }

    private RateRequest request(Long categoryId) {
        return new RateRequest("BAR", null, "UAH", categoryId, true);
    }
}
