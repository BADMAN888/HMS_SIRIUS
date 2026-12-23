package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.billing.AccrualEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface AccrualRepository extends JpaRepository<AccrualEntity, Long> {
    org.springframework.data.domain.Page<AccrualEntity> findAllByReservation_OperatorCompany_IdAndHotel_IdAndReversedFalseAndReversalOfIsNull(
            Long companyId, Long hotelId, org.springframework.data.domain.Pageable pageable);

    List<AccrualEntity> findAllByFolioId(Long folioId);

    List<AccrualEntity> findAllByHotelId(Long hotelId);

    Page<AccrualEntity> findAllByHotelId(Long hotelId, Pageable pageable);

    List<AccrualEntity> findAllByHotelIdAndIdempotencyKeyOrderByIdAsc(Long hotelId, String idempotencyKey);
    List<AccrualEntity> findAllByRecipientId(Long recipientId);

    boolean existsByIdAndHotelId(Long id, Long hotelId);

    List<AccrualEntity> findAllByReservationId(Long reservationId);

    List<AccrualEntity> findAllByReservationIdIn(List<Long> reservationIds);

    List<AccrualEntity> findAllByHotelIdAndFolioIsNull(Long hotelId);

    List<AccrualEntity> findAllByReservationIdAndFolioIsNull(
            Long reservationId
    );

    List<AccrualEntity> findAllByReversalOfId(Long accrualId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT accrual
            FROM AccrualEntity accrual
            WHERE accrual.id = :accrualId
            """)
    Optional<AccrualEntity> findByIdForUpdate(
            @Param("accrualId") Long accrualId
    );
}
