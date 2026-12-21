package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.TaxBaseType;
import com.sirius.sirius.store.enums.TaxCalculationMethod;
import com.sirius.sirius.store.enums.TaxType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record TaxRateRequest(
        @NotNull @Positive Long hotelId,
        @NotBlank @Size(max = 120) String name,
        @NotNull TaxType taxType,
        @NotNull TaxCalculationMethod calculationMethod,
        TaxBaseType baseType,
        @NotNull @DecimalMin("0.0") BigDecimal rate,
        boolean inclusive,
        boolean active
) {
}
