
package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.enums.FolioStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FolioRepository extends JpaRepository<FolioEntity, Long> {
    List<FolioEntity> findAllByCompanyIdAndHotelIdOrderByIdDesc(Long companyId, Long hotelId);
    Optional<FolioEntity> findFirstByCompanyIdAndHotelIdAndStatusOrderByIdDesc(Long companyId, Long hotelId, FolioStatus status);

    List<FolioEntity> findAllByReservationId(Long reservationId);

    List<FolioEntity> findAllByGroupBookingId(Long groupBookingId);

    Optional<FolioEntity> findFirstByGroupBookingIdOrderByIdAsc(Long groupBookingId);

    Optional<FolioEntity> findFirstByGroupBookingIdAndStatusOrderByIdAsc(
            Long groupBookingId,
            FolioStatus status
    );

    Optional<FolioEntity> findFirstByReservationIdAndGroupBookingIdAndStatusOrderByIdAsc(
            Long reservationId,
            Long groupBookingId,
            FolioStatus status
    );

    Optional<FolioEntity> findFirstByReservationIdAndGroupBookingIsNullAndStatusOrderByIdAsc(
            Long reservationId,
            FolioStatus status
    );

    List<FolioEntity> findAllByReservationIdIn(List<Long> reservationIds);

    List<FolioEntity> findAllByHotelId(Long hotelId);

    boolean existsByIdAndHotelId(Long id, Long hotelId);

    List<FolioEntity> findAllByPayerId(Long payerId);

    List<FolioEntity> findAllByRecipientId(Long recipientId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT f
            FROM FolioEntity f
            WHERE f.id = :id
            """)
    Optional<FolioEntity> findByIdForUpdate(@Param("id") Long id);
}
