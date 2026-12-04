package com.sirius.sirius.dto;

import java.math.BigDecimal;
import java.util.List;

public record PriceListResponse(
        Long id,
        Long hotelId,
        String name,
        String description,
        String currency,
        BigDecimal basePrice,
        boolean active,
        int itemCount,
        List<PriceListItemResponse> items
) {
}
