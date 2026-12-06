package com.sirius.sirius.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;

public record RatePriceListRequest(

        @NotNull
        @Positive
        Long priceListId,

        @NotNull
        LocalDate validFrom,

        LocalDate validTo,

        @Min(0) @Max(1000)
        Integer priority,

        List<@NotNull @Min(1) @Max(7) Integer> daysOfWeek
) {
    public RatePriceListRequest(Long priceListId, LocalDate validFrom, LocalDate validTo) {
        this(priceListId, validFrom, validTo, 0, List.of(1, 2, 3, 4, 5, 6, 7));
    }

    @AssertTrue(message = "must not be before validFrom")
    public boolean isValidToAfterOrEqualValidFrom() {
        return validFrom == null || validTo == null || !validTo.isBefore(validFrom);
    }

    @AssertTrue(message = "must not contain duplicates")
    public boolean isDaysOfWeekUnique() {
        return daysOfWeek == null || new HashSet<>(daysOfWeek).size() == daysOfWeek.size();
    }
}
