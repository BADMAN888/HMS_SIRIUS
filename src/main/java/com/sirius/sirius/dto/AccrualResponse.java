package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.ComponentPriceSource;
import com.sirius.sirius.store.enums.ComponentQuantityBasis;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record AccrualResponse(
        Long id,
        Long hotelId,
        Long reservationId,
        Long recipientId,
        Long folioId,
        Long facilityId,
        Long serviceComponentId,
        Long sourceRateComponentId,
        boolean includedComponent,
        ComponentPriceSource componentPriceSource,
        ComponentQuantityBasis componentQuantityBasis,
        BigDecimal componentMultiplier,
        String name,
        BigDecimal unitPrice,
        BigDecimal quantity,
        BigDecimal netAmount,
        BigDecimal taxAmount,
        BigDecimal amount,
        List<AccrualTaxResponse> taxes,
        LocalDate serviceDate,
        LocalDateTime accruedAt,
        boolean active
) {
    public AccrualResponse(
            Long id, Long hotelId, Long reservationId, Long recipientId, Long folioId,
            Long facilityId, Long serviceComponentId, Long sourceRateComponentId,
            boolean includedComponent, ComponentPriceSource componentPriceSource,
            ComponentQuantityBasis componentQuantityBasis, BigDecimal componentMultiplier,
            String name, BigDecimal unitPrice, BigDecimal quantity, BigDecimal amount,
            LocalDate serviceDate, LocalDateTime accruedAt, boolean active
    ) {
        this(id, hotelId, reservationId, recipientId, folioId, facilityId,
                serviceComponentId, sourceRateComponentId, includedComponent,
                componentPriceSource, componentQuantityBasis, componentMultiplier,
                name, unitPrice, quantity, amount, BigDecimal.ZERO, amount, List.of(),
                serviceDate, accruedAt, active);
    }
}
