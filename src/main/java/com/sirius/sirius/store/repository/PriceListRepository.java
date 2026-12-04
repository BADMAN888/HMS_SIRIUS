package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.billing.PriceListEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PriceListRepository extends JpaRepository<PriceListEntity, Long> {

    List<PriceListEntity> findAllByHotelIdOrderByNameAsc(Long hotelId);

    boolean existsByHotelIdAndName(Long hotelId, String name);

    boolean existsByHotelIdAndNameAndIdNot(Long hotelId, String name, Long id);

    boolean existsByIdAndHotelId(Long id, Long hotelId);
}
