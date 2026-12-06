package com.sirius.sirius.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record PriceListRequest(

        @NotNull
        @Positive
        Long hotelId,

        @NotBlank
        @Size(max = 100)
        String name,

        @Size(max = 500)
        String description,

        @NotBlank
        @Pattern(regexp = "^[A-Za-z]{3}$", message = "must be a 3-letter currency code")
        @Size(min = 3, max = 3)
        String currency,

        @NotNull
        @DecimalMin("0.01")
        @Digits(integer = 10, fraction = 2)
        BigDecimal basePrice,

        boolean active
) {
}
