package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.billing.BalanceTransactionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BalanceTransactionRepository
        extends JpaRepository<BalanceTransactionEntity, Long> {

    List<BalanceTransactionEntity> findAllByBalanceAccountIdOrderByCreatedAtDesc(
            Long balanceAccountId
    );

    Optional<BalanceTransactionEntity> findByIdempotencyKey(String idempotencyKey);
}
