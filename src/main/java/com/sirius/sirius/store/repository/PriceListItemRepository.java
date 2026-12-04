package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.billing.PriceListItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PriceListItemRepository extends JpaRepository<PriceListItemEntity, Long> {

    List<PriceListItemEntity> findAllByPriceListIdOrderByIdAsc(Long priceListId);

    Optional<PriceListItemEntity> findByPriceListIdAndFacilityId(Long priceListId, Long facilityId);

    void deleteByPriceListIdAndFacilityId(Long priceListId, Long facilityId);

    long countByPriceListId(Long priceListId);
}
