package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.TaxBaseType;
import com.sirius.sirius.store.enums.TaxCalculationMethod;
import com.sirius.sirius.store.enums.TaxType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TaxRateResponse(
        Long id,
        Long hotelId,
        String name,
        TaxType taxType,
        TaxCalculationMethod calculationMethod,
        TaxBaseType baseType,
        BigDecimal rate,
        boolean inclusive,
        boolean active,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
