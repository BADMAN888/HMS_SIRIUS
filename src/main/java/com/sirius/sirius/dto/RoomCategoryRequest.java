package com.sirius.sirius.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record RoomCategoryRequest(

        @NotBlank
        @Size(max = 20)
        String name,

        @Size(max = 100)
        String description,

        @Min(1)
        int countOfBeds,

        @NotNull
        @Positive
        Long hotelId,

        @DecimalMin("1.00")
        BigDecimal areaSqm,

        @Min(1)
        Integer maxAdults,

        @Min(0)
        Integer maxChildren,

        @Size(max = 50)
        String bedType,

        @Size(max = 500)
        String amenities
) {
    public RoomCategoryRequest {
        maxAdults = maxAdults == null ? 2 : maxAdults;
        maxChildren = maxChildren == null ? 1 : maxChildren;
    }

    public RoomCategoryRequest(String name, String description, int countOfBeds, Long hotelId) {
        this(name, description, countOfBeds, hotelId, null, 2, 1, null, null);
    }
}
