package com.sirius.sirius.dto;

import java.math.BigDecimal;

public record AdjustPriceListRequest(
        BigDecimal percentDelta,
        BigDecimal fixedDelta,
        Integer roundTo,
        boolean includeBasePrice,
        boolean includeItems
) {
}
