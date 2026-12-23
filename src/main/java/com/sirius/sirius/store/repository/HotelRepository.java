package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.hotel.HotelEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HotelRepository extends JpaRepository<HotelEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from HotelEntity h where h.id = :id")
    Optional<HotelEntity> findByIdForUpdate(@Param("id") Long id);

    Optional<HotelEntity> findByHotelName(String hotelName);

    boolean existsByHotelName(String hotelName);
}
