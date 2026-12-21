package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.TaxCalculationMethod;
import com.sirius.sirius.store.enums.TaxType;

import java.math.BigDecimal;

public record AccrualTaxResponse(
        Long id,
        Long taxRateId,
        String taxName,
        TaxType taxType,
        TaxCalculationMethod calculationMethod,
        BigDecimal rate,
        BigDecimal baseAmount,
        BigDecimal taxAmount,
        boolean inclusive
) {
}
