package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.ReservationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Collection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ReservationRepository
        extends JpaRepository<ReservationEntity, Long> {
    Page<ReservationEntity> findAllByOperatorCompanyIdAndRoom_Hotel_Id(Long companyId, Long hotelId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select r
            from ReservationEntity r
            where r.id = :id
            """)
    Optional<ReservationEntity> findByIdForUpdate(@Param("id") Long id);

    boolean existsByConfirmationNumber(String confirmationNumber);

    boolean existsByIdAndRoom_Hotel_Id(Long id, Long hotelId);

    List<ReservationEntity> findAllByRoom_Hotel_Id(Long hotelId);

    Page<ReservationEntity> findAllByRoom_Hotel_Id(Long hotelId, Pageable pageable);

    List<ReservationEntity> findAllByGroupBooking_IdIn(Collection<Long> groupIds);

    List<ReservationEntity> findByRoomId(Long roomId);

    boolean existsByRoomIdAndStatus(Long roomId, ReservationStatus status);

    List<ReservationEntity> findByStatus(ReservationStatus status);

    Page<ReservationEntity> findByStatus(ReservationStatus status, Pageable pageable);

    Page<ReservationEntity> findByStatusAndRoom_Hotel_Id(
            ReservationStatus status,
            Long hotelId,
            Pageable pageable
    );

    @Query("""
            select case when count(r) > 0 then true else false end
            from ReservationEntity r
            where r.room.id = :roomId
              and r.status not in :excludedStatuses
              and r.checkIn < :checkOut
              and r.checkOut > :checkIn
            """)
    boolean existsOverlappingReservation(
            @Param("roomId") Long roomId,
            @Param("checkIn") LocalDateTime checkIn,
            @Param("checkOut") LocalDateTime checkOut,
            @Param("excludedStatuses") List<ReservationStatus> excludedStatuses
    );

    @Query("""
            select case when count(r) > 0 then true else false end
            from ReservationEntity r
            where r.id <> :reservationId
              and r.room.id = :roomId
              and r.status not in :excludedStatuses
              and r.checkIn < :checkOut
              and r.checkOut > :checkIn
            """)
    boolean existsOverlappingReservationExcludingId(
            @Param("reservationId") Long reservationId,
            @Param("roomId") Long roomId,
            @Param("checkIn") LocalDateTime checkIn,
            @Param("checkOut") LocalDateTime checkOut,
            @Param("excludedStatuses") List<ReservationStatus> excludedStatuses
    );

    List<ReservationEntity> findAllByCheckInGreaterThanEqualAndCheckInLessThan(
            LocalDateTime start,
            LocalDateTime end
    );

    List<ReservationEntity> findAllByCheckOutGreaterThanEqualAndCheckOutLessThan(
            LocalDateTime start,
            LocalDateTime end
    );

    List<ReservationEntity> findAllByCheckInLessThanAndCheckOutGreaterThan(
            LocalDateTime end,
            LocalDateTime start
    );

    List<ReservationEntity> findAllByRoom_Hotel_IdAndCheckInLessThanAndCheckOutGreaterThan(
            Long hotelId,
            LocalDateTime end,
            LocalDateTime start
    );

    List<ReservationEntity> findAllByRoom_Hotel_IdAndCheckInLessThanAndCheckOutGreaterThanAndStatusNotIn(
            Long hotelId, LocalDateTime end, LocalDateTime start, Collection<ReservationStatus> excludedStatuses);

    List<ReservationEntity> findAllByRoomIdAndCheckInLessThanAndCheckOutGreaterThan(
            Long roomId,
            LocalDateTime end,
            LocalDateTime start
    );
    @Query("""
        select distinct r
        from ReservationEntity r
        left join r.guests guest
        join fetch r.room room
        join fetch room.category
        join fetch r.rate
        where r.primaryGuest.id = :profileId
           or guest.id = :profileId
        order by r.checkIn desc
        """)
    List<ReservationEntity> findAllByGuestProfileId(
            @Param("profileId") Long profileId
    );
}
