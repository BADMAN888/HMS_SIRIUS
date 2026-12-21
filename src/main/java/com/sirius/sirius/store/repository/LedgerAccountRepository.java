package com.sirius.sirius.store.repository;
import com.sirius.sirius.store.entity.billing.LedgerAccountEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface LedgerAccountRepository extends JpaRepository<LedgerAccountEntity, Long> {
    List<LedgerAccountEntity> findAllByLegalEntityIdOrderByCodeAsc(Long legalEntityId);
    boolean existsByLegalEntityIdAndCode(Long legalEntityId, String code);
}
