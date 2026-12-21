package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.billing.TaxRateEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TaxRateRepository extends JpaRepository<TaxRateEntity, Long> {

    List<TaxRateEntity> findAllByHotelIdOrderByIdAsc(Long hotelId);

    List<TaxRateEntity> findAllByHotelIdAndActiveTrueOrderByIdAsc(Long hotelId);

    List<TaxRateEntity> findAllByIdInAndHotelId(Iterable<Long> ids, Long hotelId);
}
