package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.AuditLogEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogRepository extends JpaRepository<AuditLogEntity, Long> {
    Page<AuditLogEntity> findAllByHotelIdOrderByOccurredAtDesc(Long hotelId, Pageable pageable);
    Page<AuditLogEntity> findAllByOrderByOccurredAtDesc(Pageable pageable);
}