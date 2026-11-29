package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.CashOperationResponse;
import com.sirius.sirius.dto.CashRegisterResponse;
import com.sirius.sirius.dto.CashShiftResponse;
import com.sirius.sirius.store.enums.CashOperationType;
import com.sirius.sirius.store.enums.PaymentMethod;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
public class CashReportSnapshotBuilder {
    private final ObjectMapper objectMapper;

    public String build(
            CashRegisterResponse register,
            CashShiftResponse shift,
            List<CashOperationResponse> operations,
            LocalDateTime generatedAt
    ) {
        ReportSnapshot snapshot = new ReportSnapshot(
                generatedAt,
                register.hotelName(),
                register.legalEntityName(),
                register.edrpou(),
                register.name(),
                shift.id(),
                shift.openedByEmail(),
                shift.openedAt(),
                shift.openingBalance(),
                shift.cashPayments(),
                shift.cashRefunds(),
                shift.serviceIn(),
                shift.serviceOut(),
                shift.cardPayments(),
                shift.cardRefunds(),
                shift.bankTransferPayments(),
                shift.bankRefunds(),
                shift.currentCash(),
                shift.closingBalanceActual(),
                shift.difference(),
                operations.size(),
                operationSnapshots(operations));
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Не вдалося сформувати знімок касового звіту", exception);
        }
    }

    private List<OperationSnapshot> operationSnapshots(List<CashOperationResponse> operations) {
        return operations.stream()
                .map(operation -> new OperationSnapshot(
                        operation.id(),
                        operation.operationType(),
                        operation.paymentMethod(),
                        operation.amount(),
                        operation.operationDate()))
                .toList();
    }

    private record ReportSnapshot(
            LocalDateTime generatedAt,
            String hotel,
            String legalEntity,
            String edrpou,
            String cashRegister,
            Long shiftId,
            String cashier,
            LocalDateTime openedAt,
            BigDecimal openingBalance,
            BigDecimal cashPayments,
            BigDecimal cashRefunds,
            BigDecimal serviceIn,
            BigDecimal serviceOut,
            BigDecimal cardPayments,
            BigDecimal cardRefunds,
            BigDecimal bankTransferPayments,
            BigDecimal bankRefunds,
            BigDecimal expectedCash,
            BigDecimal actualCash,
            BigDecimal difference,
            int operationCount,
            List<OperationSnapshot> operations
    ) {}

    private record OperationSnapshot(
            Long id,
            CashOperationType type,
            PaymentMethod method,
            BigDecimal amount,
            LocalDateTime date
    ) {}
}
