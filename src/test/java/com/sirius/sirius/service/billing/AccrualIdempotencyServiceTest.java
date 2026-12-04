package com.sirius.sirius.service.billing;

import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.util.PostgresAdvisoryLock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
    void rejectsReusingKeyForDifferentRequest() {
        AccrualEntity existing = new AccrualEntity();
        existing.setIdempotencyHash("original-hash");
        when(accrualRepository.findAllByHotelIdAndIdempotencyKeyOrderByIdAsc(7L, "request-1"))
                .thenReturn(List.of(existing));

        assertThatThrownBy(() -> service.findExisting(7L, "request-1", "different-hash"))
                .isInstanceOf(ConflictException.class);
    }
}
