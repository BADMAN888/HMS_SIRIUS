package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.hotel.HousekeepingChecklistItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HousekeepingChecklistItemRepository extends JpaRepository<HousekeepingChecklistItemEntity, Long> {
    List<HousekeepingChecklistItemEntity> findAllByTaskIdOrderBySortOrderAscIdAsc(Long taskId);
}
