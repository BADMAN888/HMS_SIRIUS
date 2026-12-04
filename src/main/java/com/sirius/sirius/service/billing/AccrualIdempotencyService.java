package com.sirius.sirius.service.billing;

import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.util.PostgresAdvisoryLock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

@Component
@RequiredArgsConstructor
public class AccrualIdempotencyService {
    private static final String DIFFERENT_REQUEST = "Idempotency key was already used for a different accrual request";

    private final AccrualRepository accrualRepository;
    private final PostgresAdvisoryLock advisoryLock;

    public List<AccrualEntity> findExisting(Long hotelId, String key, String requestHash) {
        validateKey(key);
        advisoryLock.lock("accrual:" + hotelId + ":" + key);

        List<AccrualEntity> existing = accrualRepository
                .findAllByHotelIdAndIdempotencyKeyOrderByIdAsc(hotelId, key);
        if (existing.isEmpty()) return null;
        if (existing.stream().anyMatch(row -> !requestHash.equals(row.getIdempotencyHash()))) {
            throw new ConflictException(DIFFERENT_REQUEST);
        }
        return existing;
    }

    public static String fingerprint(Object... values) {
        StringBuilder canonical = new StringBuilder();
        for (Object value : values) {
            String encoded = value == null ? "<null>"
                    : value instanceof BigDecimal decimal
                    ? decimal.stripTrailingZeros().toPlainString()
                    : value.toString();
            canonical.append(encoded.length()).append(':').append(encoded).append(';');
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    public static void validateKey(String key) {
        if (key == null || key.isBlank() || key.length() > 64) {
            throw new ValidationException("Вкажіть ключ ідемпотентності довжиною до 64 символів");
        }
    }
}
