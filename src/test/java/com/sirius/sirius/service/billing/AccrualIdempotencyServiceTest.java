package com.sirius.sirius.service.billing;

import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.util.PostgresAdvisoryLock;
import org.junit.jupiter.api.Test;
import com.sirius.sirius.exception.ValidationException;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccrualIdempotencyServiceTest {

    @Mock
    private AccrualRepository accrualRepository;
    @Mock
    private PostgresAdvisoryLock advisoryLock;
    @InjectMocks
    private AccrualIdempotencyService service;

    @Test
    void returnsPriorRowsForSameKeyAndRequest() {
        AccrualEntity existing = new AccrualEntity();
        existing.setIdempotencyHash("hash");
        when(accrualRepository.findAllByHotelIdAndIdempotencyKeyOrderByIdAsc(7L, "request-1"))
                .thenReturn(List.of(existing));

        assertThat(service.findExisting(7L, "request-1", "hash")).containsExactly(existing);

        verify(advisoryLock).lock("accrual:7:request-1");
    }

    @Test
    void serializesConcurrentRetriesByTakingLockBeforeReadingRows() {
        when(accrualRepository.findAllByHotelIdAndIdempotencyKeyOrderByIdAsc(7L, "request-1"))
                .thenReturn(List.of());

        service.findExisting(7L, "request-1", "hash");

        InOrder order = inOrder(advisoryLock, accrualRepository);
        order.verify(advisoryLock).lock("accrual:7:request-1");
        order.verify(accrualRepository)
                .findAllByHotelIdAndIdempotencyKeyOrderByIdAsc(7L, "request-1");
    }

    @Test
    void rejectsReusingKeyForDifferentRequest() {
        AccrualEntity existing = new AccrualEntity();
        existing.setIdempotencyHash("original-hash");
        when(accrualRepository.findAllByHotelIdAndIdempotencyKeyOrderByIdAsc(7L, "request-1"))
                .thenReturn(List.of(existing));

        assertThatThrownBy(() -> service.findExisting(7L, "request-1", "different-hash"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void fingerprintIgnoresEquivalentBigDecimalScale() {
        String first = AccrualIdempotencyService.fingerprint(
                "single", 7L, null, null, LocalDate.of(2026, 2, 1),
                new BigDecimal("2"), new BigDecimal("10.00")
        );
        String second = AccrualIdempotencyService.fingerprint(
                "single", 7L, null, null, LocalDate.of(2026, 2, 1),
                new BigDecimal("2.000"), new BigDecimal("10")
        );

        assertThat(first).isEqualTo(second);
    }

    @Test
    void fingerprintChangesWhenFingerprintInputChanges() {
        String first = AccrualIdempotencyService.fingerprint(
                "single", 7L, 11L, null, LocalDate.of(2026, 2, 1),
                BigDecimal.ONE
        );
        String second = AccrualIdempotencyService.fingerprint(
                "single", 7L, 12L, null, LocalDate.of(2026, 2, 1),
                BigDecimal.ONE
        );

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void validateKeyRejectsBlankAndOversizedKeys() {
        assertThatThrownBy(() -> AccrualIdempotencyService.validateKey(" "))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> AccrualIdempotencyService.validateKey("x".repeat(65)))
                .isInstanceOf(ValidationException.class);
    }
}
