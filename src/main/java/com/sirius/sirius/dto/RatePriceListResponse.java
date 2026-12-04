package com.sirius.sirius.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record RatePriceListResponse(
        Long id,
        Long rateId,
        Long priceListId,
        String priceListName,
        String currency,
        BigDecimal basePrice,
        int itemCount,
        LocalDate validFrom,
        LocalDate validTo,
        int priority,
        List<Integer> daysOfWeek
) {
}
