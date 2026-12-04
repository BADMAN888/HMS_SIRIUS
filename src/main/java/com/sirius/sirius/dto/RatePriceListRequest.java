package com.sirius.sirius.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;
import java.util.List;

public record RatePriceListRequest(

        @NotNull
        @Positive
        Long priceListId,

        @NotNull
        LocalDate validFrom,

        LocalDate validTo,

        Integer priority,

        List<Integer> daysOfWeek
) {
    public RatePriceListRequest(Long priceListId, LocalDate validFrom, LocalDate validTo) {
        this(priceListId, validFrom, validTo, 0, List.of(1, 2, 3, 4, 5, 6, 7));
    }
}
