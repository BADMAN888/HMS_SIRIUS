package com.sirius.sirius.dto;

import java.math.BigDecimal;

public record RoomCategoryResponse(
        Long id,
        String name,
        String description,
        int countOfBeds,
        Long hotelId,
        BigDecimal areaSqm,
        int maxAdults,
        int maxChildren,
        String bedType,
        String amenities
) {
    public RoomCategoryResponse(Long id, String name, String description, int countOfBeds, Long hotelId) {
        this(id, name, description, countOfBeds, hotelId, null, 2, 1, null, null);
    }
}
