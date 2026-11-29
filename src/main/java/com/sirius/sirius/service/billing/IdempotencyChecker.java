package com.sirius.sirius.service.billing;

import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.PaymentEntity;
import com.sirius.sirius.store.enums.PaymentMethod;
import com.sirius.sirius.store.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.PreparedStatement;

@Component
@RequiredArgsConstructor
public class IdempotencyChecker {
    private static final String DIFFERENT_REQUEST = "Idempotency key was already used for a different request";

    private final PaymentRepository paymentRepository;
    private final HotelAccessService hotelAccess;
    private final JdbcTemplate jdbcTemplate;

    public PaymentEntity findPayment(String key, Long folioId, PaymentMethod method, BigDecimal amount) {
        PaymentEntity existing = findByKey(key);
        if (existing == null) return null;
        verifyFolioAccess(existing);
        if (existing.getReversalOf() != null
                || !folioId.equals(folioId(existing))
                || existing.getMethod() != method
                || existing.getAmount().compareTo(amount) != 0) {
            throw new ConflictException(DIFFERENT_REQUEST);
        }
        return existing;
    }

    public PaymentEntity findRefund(String key, Long paymentId, Long folioId,
                                    PaymentMethod method, BigDecimal amount) {
        PaymentEntity existing = findByKey(key);
        if (existing == null) return null;
        verifyFolioAccess(existing);
        if (existing.getReversalOf() == null
                || !paymentId.equals(existing.getReversalOf().getId())
                || !folioId.equals(folioId(existing))
                || existing.getMethod() != method
                || existing.getAmount().signum() >= 0
                || existing.getAmount().abs().compareTo(amount) != 0) {
            throw new ConflictException(DIFFERENT_REQUEST);
        }
        return existing;
    }

    private PaymentEntity findByKey(String key) {
        if (key == null) return null;
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "select pg_advisory_xact_lock(hashtext(?))")) {
                statement.setString(1, key);
                statement.execute();
            }
            return null;
        });
        return paymentRepository.findByIdempotencyKey(key).orElse(null);
    }

    private void verifyFolioAccess(PaymentEntity payment) {
        Long folioId = folioId(payment);
        if (folioId == null || !hotelAccess.canAccessFolio(folioId)) {
            throw new ForbiddenException("Access denied to the folio");
        }
    }

    private Long folioId(PaymentEntity payment) {
        return payment.getFolio() == null ? null : payment.getFolio().getId();
    }
}
