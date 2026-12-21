package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.billing.LegalEntityBankAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface LegalEntityBankAccountRepository extends JpaRepository<LegalEntityBankAccount, Long> {
    List<LegalEntityBankAccount> findAllByLegalEntityIdOrderByIdAsc(Long legalEntityId);
    Optional<LegalEntityBankAccount> findByIdAndLegalEntityId(Long id, Long legalEntityId);
    boolean existsByLegalEntityIdAndIban(Long legalEntityId, String iban);
    boolean existsByLegalEntityIdAndIbanAndIdNot(Long legalEntityId, String iban, Long id);
}
