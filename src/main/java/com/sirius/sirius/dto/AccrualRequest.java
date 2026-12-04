
package com.sirius.sirius.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record AccrualRequest(

        @NotNull
        @Positive
        Long facilityId,

        @Positive
        Long reservationId,

        @Positive
        Long recipientId,

        @Positive
        Long folioId,

        @NotNull
        LocalDate serviceDate,

        @NotNull
        @Positive
        @Digits(integer = 7, fraction = 3)
        BigDecimal quantity,

        @NotBlank @Size(max = 64) String idempotencyKey
) {
}
