package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.billing.FolioDocumentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface FolioDocumentRepository extends JpaRepository<FolioDocumentEntity, Long> {
    List<FolioDocumentEntity> findAllByHotelIdOrderByIdDesc(Long hotelId);
    boolean existsByFolioIdAndStatus(Long folioId, String status);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from FolioDocumentEntity d where d.id = :id")
    Optional<FolioDocumentEntity> findByIdForUpdate(@Param("id") Long id);
}
