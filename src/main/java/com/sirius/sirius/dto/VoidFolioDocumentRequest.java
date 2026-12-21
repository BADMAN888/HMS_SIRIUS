package com.sirius.sirius.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VoidFolioDocumentRequest(@NotBlank @Size(max = 500) String reason) {}
