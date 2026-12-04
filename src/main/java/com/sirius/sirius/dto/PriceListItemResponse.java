package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.FacilityType;

import java.math.BigDecimal;

public record PriceListItemResponse(
        Long id,
        Long priceListId,
        Long facilityId,
        String facilityName,
        String facilityUnit,
        FacilityType facilityType,
        BigDecimal price
) {
}
