package com.sirius.sirius.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BankAccountRequest(
        @NotBlank @Size(max = 42) String iban,
        @NotBlank @Size(max = 255) String bankName,
        @NotBlank @Size(min = 3, max = 3) String currency,
        boolean active
) {}
