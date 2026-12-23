package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.billing.LegalEntityEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LegalEntityRepository extends JpaRepository<LegalEntityEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from LegalEntityEntity e where e.id = :id")
    Optional<LegalEntityEntity> findByIdForUpdate(@Param("id") Long id);
    boolean existsByEdrpou(String edrpou);
    boolean existsByEdrpouAndIdNot(String edrpou, Long id);
    List<LegalEntityEntity> findAllByHotels_Id(Long hotelId);
    boolean existsByIdAndHotels_Id(Long id, Long hotelId);
}
