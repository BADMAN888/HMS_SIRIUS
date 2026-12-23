package com.sirius.sirius.store.repository;
import com.sirius.sirius.store.entity.billing.CompanyHistoryEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface CompanyHistoryRepository extends JpaRepository<CompanyHistoryEntity, Long> {
    List<CompanyHistoryEntity> findAllByCompanyIdOrderByChangedAtDescIdDesc(Long companyId);
    java.util.Optional<CompanyHistoryEntity> findFirstByCompanyIdAndFieldNotOrderByChangedAtDescIdDesc(Long companyId, String field);
}
