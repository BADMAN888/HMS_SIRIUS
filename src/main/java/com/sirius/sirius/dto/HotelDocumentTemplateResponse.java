package com.sirius.sirius.dto;

import java.time.LocalDateTime;

public record HotelDocumentTemplateResponse(
        Long id,
        Long hotelId,
        String templateKey,
        String title,
        String subject,
        String headerText,
        String bodyText,
        String footerText,
        boolean customized,
        LocalDateTime updatedAt
) {
}
