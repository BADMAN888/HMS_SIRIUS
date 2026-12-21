package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.billing.AccrualTaxEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AccrualTaxRepository extends JpaRepository<AccrualTaxEntity, Long> {

    List<AccrualTaxEntity> findAllByAccrualId(Long accrualId);
}
