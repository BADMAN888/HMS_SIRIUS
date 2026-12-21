package com.sirius.sirius.dto;

import jakarta.validation.constraints.*;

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

        boolean active
) {
}
