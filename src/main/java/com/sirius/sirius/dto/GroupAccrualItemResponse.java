package com.sirius.sirius.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record GroupAccrualItemResponse(
        Long id,
        Long reservationId,
        String roomNumber,
        String guestName,
        Long folioId,
        boolean isGroupFolio,
        Long facilityId,
        String name,
        BigDecimal unitPrice,
        BigDecimal quantity,
        BigDecimal amount,
        LocalDate serviceDate,
        boolean isAccommodation,
        boolean isTouristTax,
        boolean isMinibar
) {}
