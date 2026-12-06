package com.sirius.sirius.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ClonePriceListRequest(

        @NotBlank
        @Size(max = 100)
        String name,

        @DecimalMin(value = "-100.00") @DecimalMax(value = "1000.00") @Digits(integer = 4, fraction = 2)
        BigDecimal percentDelta,

        @DecimalMin(value = "-1000000.00") @DecimalMax(value = "1000000.00") @Digits(integer = 7, fraction = 2)
        BigDecimal fixedDelta,

        @Min(1) @Max(100000)
        Integer roundTo
) {
}
