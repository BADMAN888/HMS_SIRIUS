package com.sirius.sirius.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record GroupAccrualItemResponse(
        Long id,
        Long hotelId,
        Long reservationId,
        Long recipientId,
        String roomNumber,
        String guestName,
        Long folioId,
        boolean isGroupFolio,
        Long facilityId,
        Long serviceComponentId,
        Long sourceRateComponentId,
        boolean includedComponent,
        String componentPriceSource,
        String componentQuantityBasis,
        BigDecimal componentMultiplier,
        String name,
        BigDecimal unitPrice,
        BigDecimal quantity,
        BigDecimal amount,
        LocalDate serviceDate,
        java.time.LocalDateTime accruedAt,
        boolean active,
        boolean isAccommodation,
        boolean isTouristTax,
        boolean isMinibar
) {}
