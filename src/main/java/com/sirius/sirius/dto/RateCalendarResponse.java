package com.sirius.sirius.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record RateCalendarResponse(
        LocalDate from,
        LocalDate to,
        List<LocalDate> dates,
        List<RateCalendarRow> rows
) {
    public record RateCalendarRow(
            Long rateId,
            String rateName,
            Long categoryId,
            String categoryName,
            String currency,
            boolean active,
            int gapDays,
            List<RateCalendarCell> cells
    ) {}

    public record RateCalendarCell(
            LocalDate date,
            Long priceListId,
            String priceListName,
            BigDecimal basePrice,
            int priority,
            boolean fallbackPrice
    ) {}
}
