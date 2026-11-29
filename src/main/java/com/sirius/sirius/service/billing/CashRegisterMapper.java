package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.CashLegalEntityTotalsResponse;
import com.sirius.sirius.dto.CashRegisterResponse;
import com.sirius.sirius.dto.CashShiftResponse;
import com.sirius.sirius.store.entity.billing.CashOperationEntity;
import com.sirius.sirius.store.entity.billing.CashRegisterEntity;
import com.sirius.sirius.store.entity.billing.CashRegisterShiftEntity;
import com.sirius.sirius.store.entity.billing.LegalEntityEntity;
import com.sirius.sirius.store.enums.CashOperationType;
import com.sirius.sirius.store.enums.PaymentMethod;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
public class CashRegisterMapper {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    public CashRegisterResponse toRegisterResponse(CashRegisterEntity register) {
        LegalEntityEntity legalEntity = register.getLegalEntity();
        return new CashRegisterResponse(
                register.getId(), register.getHotel().getId(), register.getHotel().getHotelName(),
                legalEntity.getId(), legalEntity.getFullName(), legalEntity.getShortName(),
                legalEntity.getEdrpou(), register.getName(), register.getCurrency(),
                register.isActive(), register.getCreatedAt());
    }

    public CashShiftResponse toShiftResponse(
            CashRegisterShiftEntity shift,
            List<CashOperationEntity> operations,
            BigDecimal currentCash
    ) {
        ShiftTotals totals = shiftTotals(operations);
        var openedBy = shift.getOpenedBy();
        var closedBy = shift.getClosedBy();
        return new CashShiftResponse(
                shift.getId(), shift.getCashRegister().getId(), shift.getStatus(),
                openedBy.getId(), openedBy.getEmail(), shift.getOpenedAt(), shift.getOpeningBalance(),
                totals.cashPayments(), totals.cashRefunds(), totals.serviceIn(), totals.serviceOut(),
                currentCash, totals.cardPayments(), totals.cardRefunds(), totals.bankPayments(),
                totals.bankRefunds(), operations.size(), closedBy == null ? null : closedBy.getId(),
                closedBy == null ? null : closedBy.getEmail(), shift.getClosedAt(),
                shift.getClosingBalanceExpected(), shift.getClosingBalanceActual(), shift.getDifference());
    }

    public CashLegalEntityTotalsResponse toLegalEntityTotals(List<CashOperationEntity> operations) {
        LegalEntityEntity legalEntity = operations.get(0).getLegalEntity();
        Totals totals = new Totals();
        operations.forEach(operation -> totals.add(operation));
        return new CashLegalEntityTotalsResponse(
                legalEntity.getId(), legalEntity.getFullName(), legalEntity.getShortName(),
                legalEntity.getEdrpou(), totals.receipts, totals.outflows,
                totals.receipts.subtract(totals.outflows), totals.cash, totals.card,
                totals.cardRefunds, totals.bank, totals.bankRefunds, totals.serviceIn,
                totals.serviceOut, totals.refunds);
    }

    private ShiftTotals shiftTotals(List<CashOperationEntity> operations) {
        ShiftTotals totals = new ShiftTotals();
        operations.forEach(totals::add);
        return totals;
    }

    private static final class ShiftTotals {
        private BigDecimal cashPayments = ZERO;
        private BigDecimal cashRefunds = ZERO;
        private BigDecimal serviceIn = ZERO;
        private BigDecimal serviceOut = ZERO;
        private BigDecimal cardPayments = ZERO;
        private BigDecimal cardRefunds = ZERO;
        private BigDecimal bankPayments = ZERO;
        private BigDecimal bankRefunds = ZERO;

        private void add(CashOperationEntity operation) {
            BigDecimal amount = operation.getAmount();
            switch (operation.getOperationType()) {
                case PAYMENT, BALANCE_DEPOSIT -> addPayment(operation.getPaymentMethod(), amount);
                case REFUND -> addRefund(operation.getPaymentMethod(), amount);
                case SERVICE_IN -> serviceIn = serviceIn.add(amount);
                case SERVICE_OUT -> serviceOut = serviceOut.add(amount);
            }
        }

        private void addPayment(PaymentMethod method, BigDecimal amount) {
            if (method == PaymentMethod.CASH) cashPayments = cashPayments.add(amount);
            if (method == PaymentMethod.CARD) cardPayments = cardPayments.add(amount);
            if (method == PaymentMethod.BANK_TRANSFER) bankPayments = bankPayments.add(amount);
        }

        private void addRefund(PaymentMethod method, BigDecimal amount) {
            if (method == PaymentMethod.CASH) cashRefunds = cashRefunds.add(amount);
            if (method == PaymentMethod.CARD) cardRefunds = cardRefunds.add(amount);
            if (method == PaymentMethod.BANK_TRANSFER) bankRefunds = bankRefunds.add(amount);
        }

        private BigDecimal cashPayments() { return cashPayments; }
        private BigDecimal cashRefunds() { return cashRefunds; }
        private BigDecimal serviceIn() { return serviceIn; }
        private BigDecimal serviceOut() { return serviceOut; }
        private BigDecimal cardPayments() { return cardPayments; }
        private BigDecimal cardRefunds() { return cardRefunds; }
        private BigDecimal bankPayments() { return bankPayments; }
        private BigDecimal bankRefunds() { return bankRefunds; }
    }

    private static final class Totals {
        private BigDecimal receipts = ZERO;
        private BigDecimal outflows = ZERO;
        private BigDecimal cash = ZERO;
        private BigDecimal card = ZERO;
        private BigDecimal cardRefunds = ZERO;
        private BigDecimal bank = ZERO;
        private BigDecimal bankRefunds = ZERO;
        private BigDecimal serviceIn = ZERO;
        private BigDecimal serviceOut = ZERO;
        private BigDecimal refunds = ZERO;

        private void add(CashOperationEntity operation) {
            BigDecimal amount = operation.getAmount();
            switch (operation.getOperationType()) {
                case PAYMENT, BALANCE_DEPOSIT -> addReceipt(operation.getPaymentMethod(), amount);
                case REFUND -> addRefund(operation.getPaymentMethod(), amount);
                case SERVICE_IN -> addServiceIn(amount);
                case SERVICE_OUT -> addServiceOut(amount);
            }
        }

        private void addReceipt(PaymentMethod method, BigDecimal amount) {
            receipts = receipts.add(amount);
            if (method == PaymentMethod.CASH) cash = cash.add(amount);
            if (method == PaymentMethod.CARD) card = card.add(amount);
            if (method == PaymentMethod.BANK_TRANSFER) bank = bank.add(amount);
        }

        private void addRefund(PaymentMethod method, BigDecimal amount) {
            outflows = outflows.add(amount);
            refunds = refunds.add(amount);
            if (method == PaymentMethod.CARD) cardRefunds = cardRefunds.add(amount);
            if (method == PaymentMethod.BANK_TRANSFER) bankRefunds = bankRefunds.add(amount);
        }

        private void addServiceIn(BigDecimal amount) {
            receipts = receipts.add(amount);
            serviceIn = serviceIn.add(amount);
            cash = cash.add(amount);
        }

        private void addServiceOut(BigDecimal amount) {
            outflows = outflows.add(amount);
            serviceOut = serviceOut.add(amount);
        }
    }
}
