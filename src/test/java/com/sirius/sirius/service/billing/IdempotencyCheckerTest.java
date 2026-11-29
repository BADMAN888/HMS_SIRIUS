package com.sirius.sirius.service.billing;

import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.billing.PaymentEntity;
import com.sirius.sirius.store.enums.PaymentMethod;
import com.sirius.sirius.store.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class IdempotencyCheckerTest {
    @Test
    void identicalPaymentReplayChecksAccessAndLocksBeforeLookup() {
        PaymentRepository payments = mock(PaymentRepository.class);
        HotelAccessService access = mock(HotelAccessService.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PaymentEntity existing = payment(10L, PaymentMethod.CASH, "100.00");
        when(payments.findByIdempotencyKey("key-1")).thenReturn(Optional.of(existing));
        when(access.canAccessFolio(7L)).thenReturn(true);
        IdempotencyChecker checker = new IdempotencyChecker(payments, access, jdbc);

        assertSame(existing, checker.findPayment("key-1", 7L, PaymentMethod.CASH, new BigDecimal("100.0")));

        var order = inOrder(jdbc, payments, access);
        order.verify(jdbc).execute(any(ConnectionCallback.class));
        order.verify(payments).findByIdempotencyKey("key-1");
        order.verify(access).canAccessFolio(7L);
    }

    @Test
    void reusedKeyWithDifferentRequestOrInaccessibleFolioIsRejected() {
        PaymentRepository payments = mock(PaymentRepository.class);
        HotelAccessService access = mock(HotelAccessService.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PaymentEntity existing = payment(10L, PaymentMethod.CASH, "100.00");
        when(payments.findByIdempotencyKey("key-1")).thenReturn(Optional.of(existing));
        when(access.canAccessFolio(7L)).thenReturn(true, false);
        IdempotencyChecker checker = new IdempotencyChecker(payments, access, jdbc);

        ConflictException mismatch = assertThrows(ConflictException.class,
                () -> checker.findPayment("key-1", 7L, PaymentMethod.CARD, new BigDecimal("100.00")));
        assertEquals("Idempotency key was already used for a different request", mismatch.getMessage());
        assertThrows(ForbiddenException.class,
                () -> checker.findPayment("key-1", 7L, PaymentMethod.CASH, new BigDecimal("100.00")));
    }

    @Test
    void refundReplayMustMatchOriginalPaymentAndRefundAmount() {
        PaymentRepository payments = mock(PaymentRepository.class);
        HotelAccessService access = mock(HotelAccessService.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PaymentEntity original = payment(10L, PaymentMethod.CASH, "100.00");
        PaymentEntity refund = payment(11L, PaymentMethod.CASH, "-40.00");
        refund.setReversalOf(original);
        when(payments.findByIdempotencyKey("refund-key")).thenReturn(Optional.of(refund));
        when(access.canAccessFolio(7L)).thenReturn(true);
        IdempotencyChecker checker = new IdempotencyChecker(payments, access, jdbc);

        assertSame(refund, checker.findRefund("refund-key", 10L, 7L, PaymentMethod.CASH,
                new BigDecimal("40.0")));
        assertThrows(ConflictException.class, () -> checker.findRefund("refund-key", 10L, 7L,
                PaymentMethod.CASH, new BigDecimal("50.00")));
        assertThrows(ConflictException.class, () -> checker.findRefund("refund-key", 12L, 7L,
                PaymentMethod.CASH, new BigDecimal("40.00")));
    }

    private PaymentEntity payment(long id, PaymentMethod method, String amount) {
        FolioEntity folio = new FolioEntity();
        folio.setId(7L);
        PaymentEntity payment = new PaymentEntity();
        payment.setId(id);
        payment.setFolio(folio);
        payment.setMethod(method);
        payment.setAmount(new BigDecimal(amount));
        return payment;
    }
}
