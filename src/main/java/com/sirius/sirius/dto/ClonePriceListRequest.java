package com.sirius.sirius.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ClonePriceListRequest(

        @NotBlank
        @Size(max = 100)
        String name,

        BigDecimal percentDelta,

        BigDecimal fixedDelta,

        Integer roundTo
) {
}
