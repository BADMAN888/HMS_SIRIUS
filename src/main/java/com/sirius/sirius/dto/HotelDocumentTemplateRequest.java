package com.sirius.sirius.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record HotelDocumentTemplateRequest(

        @NotBlank
        @Size(max = 150)
        String title,

        @Size(max = 255)
        String subject,

        String headerText,

        String bodyText,

        String footerText
) {
}
