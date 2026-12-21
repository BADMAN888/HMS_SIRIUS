package com.sirius.sirius.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record FolioDocumentRequest(@NotNull @Positive Long folioId, @NotBlank @Size(max = 500) String buyerName,
                                   @Size(max = 100) String buyerIdentifier, @Positive Long bankAccountId) {}
