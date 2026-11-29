package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.CashOperationResponse;
import com.sirius.sirius.store.entity.billing.CashOperationEntity;
import org.springframework.stereotype.Component;

@Component
public class CashOperationMapper {
    public CashOperationResponse toResponse(CashOperationEntity operation) {
        var legalEntity = operation.getLegalEntity();
        var register = operation.getCashRegister();
        var payment = operation.getPayment();
        var folio = operation.getFolio();
        var reservation = folio == null ? null : folio.getReservation();
        return new CashOperationResponse(
                operation.getId(), register.getId(), register.getName(), operation.getShift().getId(),
                legalEntity.getId(), legalEntity.getFullName(), legalEntity.getShortName(),
                legalEntity.getEdrpou(), operation.getOperationType(), operation.getPaymentMethod(),
                operation.getAmount(), operation.getDescription(), operation.getOperationDate(),
                payment == null ? null : payment.getId(), folio == null ? null : folio.getId(),
                reservation == null ? null : reservation.getId(),
                reservation == null ? null : reservation.getConfirmationNumber(),
                operation.getPerformedBy().getId(), operation.getPerformedBy().getEmail(),
                operation.getReversalOf() == null ? null : operation.getReversalOf().getId(),
                operation.getCreatedAt());
    }
}
