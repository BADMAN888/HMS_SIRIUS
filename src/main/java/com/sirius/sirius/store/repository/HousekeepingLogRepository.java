package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.hotel.HousekeepingLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HousekeepingLogRepository extends JpaRepository<HousekeepingLogEntity, Long> {
    List<HousekeepingLogEntity> findTop200ByHotelIdOrderByOccurredAtDesc(Long hotelId);
    List<HousekeepingLogEntity> findAllByTaskIdOrderByOccurredAtDesc(Long taskId);
}
