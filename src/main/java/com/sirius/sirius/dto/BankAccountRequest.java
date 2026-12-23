package com.sirius.sirius.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BankAccountRequest(
        @NotBlank @Size(max = 42) String iban,
        @NotBlank @Size(max = 255) String bankName,
        @NotBlank @Size(min = 3, max = 3) String currency,
        boolean active, @Size(max=11) String swift, @Size(max=255) String accountName, Boolean primary
) {
    public BankAccountRequest(String iban, String bankName, String currency, boolean active) {
        this(iban, bankName, currency, active, null, null, null);
    }
}
