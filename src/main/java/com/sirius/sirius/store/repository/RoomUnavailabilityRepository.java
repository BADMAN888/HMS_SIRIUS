package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.hotel.RoomUnavailabilityEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public interface RoomUnavailabilityRepository
        extends JpaRepository<RoomUnavailabilityEntity, Long> {

    List<RoomUnavailabilityEntity> findAllByRoomIdOrderByStartAtDesc(
            Long roomId
    );

    List<RoomUnavailabilityEntity> findAllByRoom_Hotel_IdAndStartAtLessThanAndEndAtGreaterThanOrderByStartAtAsc(
            Long hotelId,
            LocalDateTime endAt,
            LocalDateTime startAt
    );

    List<RoomUnavailabilityEntity> findAllByCompletedAtIsNullAndStartAtLessThanAndEndAtGreaterThanOrderByStartAtAsc(
            LocalDateTime endAt,
            LocalDateTime startAt
    );

    List<RoomUnavailabilityEntity> findAllByRoom_Hotel_IdAndCompletedAtIsNullAndStartAtLessThanAndEndAtGreaterThanOrderByStartAtAsc(
            Long hotelId,
            LocalDateTime endAt,
            LocalDateTime startAt
    );

    @Query("""
            SELECT u
            FROM RoomUnavailabilityEntity u
            WHERE u.room.id = :roomId
              AND u.completedAt IS NULL
              AND u.startAt < :endAt
              AND u.endAt > :startAt
            """)
    List<RoomUnavailabilityEntity> findOverlappingPeriods(
            @Param("roomId") Long roomId,
            @Param("startAt") LocalDateTime startAt,
            @Param("endAt") LocalDateTime endAt
    );

    @Query("""
            SELECT u
            FROM RoomUnavailabilityEntity u
            WHERE u.completedAt IS NULL
              AND u.endAt <= :now
            """)
    List<RoomUnavailabilityEntity> findDueForCompletion(
            @Param("now") LocalDateTime now
    );

    @Query("""
            SELECT u
            FROM RoomUnavailabilityEntity u
            WHERE u.room.hotel.id = :hotelId
              AND u.completedAt IS NULL
              AND u.startAt <= :endOfDay
              AND u.endAt >= :startOfDay
            """)
    List<RoomUnavailabilityEntity> findActiveByHotelAndDateRange(
            @Param("hotelId") Long hotelId,
            @Param("startOfDay") LocalDateTime startOfDay,
            @Param("endOfDay") LocalDateTime endOfDay
    );

    @Query("""
            SELECT u
            FROM RoomUnavailabilityEntity u
            WHERE u.room.hotel.id = :hotelId
              AND u.completedAt IS NULL
            """)
    List<RoomUnavailabilityEntity> findActiveByHotelId(
            @Param("hotelId") Long hotelId
    );

    boolean existsByIdAndRoom_Hotel_Id(Long id, Long hotelId);
    boolean existsByRoom_IdAndStartAtLessThanAndEndAtGreaterThan(Long roomId, LocalDateTime endAt, LocalDateTime startAt);
}



