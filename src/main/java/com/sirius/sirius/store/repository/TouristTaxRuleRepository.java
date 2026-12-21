package com.sirius.sirius.store.repository;
import com.sirius.sirius.store.entity.billing.TouristTaxRuleEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface TouristTaxRuleRepository extends JpaRepository<TouristTaxRuleEntity, Long> {
    List<TouristTaxRuleEntity> findAllByHotelIdOrderByValidFromDescIdDesc(Long hotelId);
    Optional<TouristTaxRuleEntity> findByIdAndHotelId(Long id, Long hotelId);
}
