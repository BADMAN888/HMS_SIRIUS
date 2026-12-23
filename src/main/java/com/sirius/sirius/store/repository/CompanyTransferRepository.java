package com.sirius.sirius.store.repository;
import com.sirius.sirius.store.entity.billing.CompanyTransferEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface CompanyTransferRepository extends JpaRepository<CompanyTransferEntity, Long> {
    List<CompanyTransferEntity> findAllByCompanyIdOrderByTransferredAtDescIdDesc(Long companyId);
    java.util.Optional<CompanyTransferEntity> findFirstByAccrualIdAndCompanyIdAndReturnedFalseOrderByIdDesc(Long accrualId, Long companyId);
}
