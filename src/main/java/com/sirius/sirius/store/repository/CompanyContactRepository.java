package com.sirius.sirius.store.repository;
import com.sirius.sirius.store.entity.billing.CompanyContactEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface CompanyContactRepository extends JpaRepository<CompanyContactEntity, Long> {
    List<CompanyContactEntity> findAllByCompanyIdOrderByPrimaryContactDescIdAsc(Long companyId);
    Optional<CompanyContactEntity> findByIdAndCompanyId(Long id, Long companyId);
    Optional<CompanyContactEntity> findByCompanyIdAndProfileId(Long companyId, Long profileId);
    Optional<CompanyContactEntity> findByCompanyIdAndPrimaryContactTrueAndActiveTrue(Long companyId);
}
