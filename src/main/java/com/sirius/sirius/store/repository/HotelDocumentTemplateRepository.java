package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.hotel.HotelDocumentTemplateEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HotelDocumentTemplateRepository extends JpaRepository<HotelDocumentTemplateEntity, Long> {

    List<HotelDocumentTemplateEntity> findAllByHotelIdOrderByTemplateKeyAsc(Long hotelId);

    Optional<HotelDocumentTemplateEntity> findByHotelIdAndTemplateKey(Long hotelId, String templateKey);
}
