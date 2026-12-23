package com.sirius.sirius.dto;

public record BankAccountResponse(Long id, Long legalEntityId, String iban, String bankName,
                                  String currency, boolean active, String swift, String accountName, boolean primary) {}
