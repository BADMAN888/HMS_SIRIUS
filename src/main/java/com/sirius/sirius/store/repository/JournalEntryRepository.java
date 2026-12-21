package com.sirius.sirius.store.repository;
import com.sirius.sirius.store.entity.billing.JournalEntryEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
public interface JournalEntryRepository extends JpaRepository<JournalEntryEntity, Long> {
    List<JournalEntryEntity> findAllByHotelIdOrderByEntryDateDescIdDesc(Long hotelId);
    Optional<JournalEntryEntity> findByDocumentId(Long documentId);
    Optional<JournalEntryEntity> findByPaymentId(Long paymentId);
    boolean existsByReversalOfId(Long id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from JournalEntryEntity e where e.id = :id")
    Optional<JournalEntryEntity> findByIdForUpdate(@Param("id") Long id);
}
