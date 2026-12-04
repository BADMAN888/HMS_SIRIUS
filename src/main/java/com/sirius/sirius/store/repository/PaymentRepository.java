
package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.billing.PaymentEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface PaymentRepository extends JpaRepository<PaymentEntity, Long> {

    java.util.Optional<PaymentEntity> findByIdempotencyKey(String idempotencyKey);

    List<PaymentEntity> findAllByFolioId(Long folioId);
    List<PaymentEntity> findAllByFolio_Hotel_Id(Long hotelId);

    Page<PaymentEntity> findAllByFolio_Hotel_Id(Long hotelId, Pageable pageable);
    List<PaymentEntity> findAllByPayerId(Long payerId);

    boolean existsByIdAndFolio_Hotel_Id(Long id, Long hotelId);

    List<PaymentEntity> findAllByReversalOfId(Long paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT payment
            FROM PaymentEntity payment
            WHERE payment.id = :paymentId
            """)
    Optional<PaymentEntity> findByIdForUpdate(
            @Param("paymentId") Long paymentId
    );
}
