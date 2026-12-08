package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.hotel.HousekeepingChecklistTemplateEntity;
import com.sirius.sirius.store.enums.HousekeepingTaskType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HousekeepingChecklistTemplateRepository extends JpaRepository<HousekeepingChecklistTemplateEntity, Long> {
    List<HousekeepingChecklistTemplateEntity> findAllByHotelIdAndTaskTypeAndActiveTrueOrderBySortOrderAsc(
            Long hotelId,
            HousekeepingTaskType taskType
    );
}
