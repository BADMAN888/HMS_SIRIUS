
package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.reservation.GuestDocumentEntity;
import com.sirius.sirius.store.enums.DocumentType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GuestDocumentRepository
        extends JpaRepository<GuestDocumentEntity, Long> {

    List<GuestDocumentEntity> findAllByProfileId(Long profileId);
    List<GuestDocumentEntity> findAllByProfile_Hotel_Id(Long hotelId);

    boolean existsByIdAndProfile_Hotel_Id(Long id, Long hotelId);

    boolean existsByHotel_IdAndDocumentTypeAndDocumentNumberHash(
            Long hotelId,
            DocumentType documentType,
            String documentNumberHash
    );

    boolean existsByHotel_IdAndDocumentTypeAndDocumentNumberHashAndIdNot(
            Long hotelId,
            DocumentType documentType,
            String documentNumberHash,
            Long id
    );
}
