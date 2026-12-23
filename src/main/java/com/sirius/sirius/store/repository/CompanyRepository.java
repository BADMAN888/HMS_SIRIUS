package com.sirius.sirius.store.repository;


import com.sirius.sirius.store.entity.billing.CompanyEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanyRepository extends JpaRepository<CompanyEntity, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select c from CompanyEntity c where c.id = :id")
    java.util.Optional<CompanyEntity> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") Long id);
    java.util.Optional<CompanyEntity> findByLegalEntityId(Long legalEntityId);
    boolean existsByLegalEntityId(Long legalEntityId);
    boolean existsByLegalEntityIdAndIdNot(Long legalEntityId, Long id);
}

