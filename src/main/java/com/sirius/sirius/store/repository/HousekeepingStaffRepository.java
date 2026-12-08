package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.hotel.HousekeepingStaffEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HousekeepingStaffRepository extends JpaRepository<HousekeepingStaffEntity, Long> {
    List<HousekeepingStaffEntity> findAllByHotelIdOrderByFullNameAsc(Long hotelId);
    List<HousekeepingStaffEntity> findAllByHotelIdAndActiveTrueOrderByFullNameAsc(Long hotelId);
    Optional<HousekeepingStaffEntity> findByHotelIdAndUserId(Long hotelId, Long userId);
}
