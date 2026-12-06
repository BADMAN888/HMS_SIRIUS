package com.sirius.sirius.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.math.BigDecimal;

public record AdjustPriceListRequest(
        @DecimalMin(value = "-100.00") @DecimalMax(value = "1000.00") @Digits(integer = 4, fraction = 2)
        BigDecimal percentDelta,

        @DecimalMin(value = "-1000000.00") @DecimalMax(value = "1000000.00") @Digits(integer = 7, fraction = 2)
        BigDecimal fixedDelta,

        @Min(1) @Max(100000)
        Integer roundTo,

        boolean includeBasePrice,
        boolean includeItems
) {
    @AssertTrue(message = "at least one target (includeBasePrice or includeItems) must be selected")
    public boolean isAnyTargetSelected() {
        return includeBasePrice || includeItems;
    }

    @AssertTrue(message = "at least one adjustment (percentDelta, fixedDelta or roundTo) must be provided")
    public boolean isAnyAdjustmentProvided() {
        return percentDelta != null || fixedDelta != null || roundTo != null;
    }
}
