
package com.sirius.sirius.store.entity.reservation;

import com.sirius.sirius.store.enums.DocumentType;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.security.DocumentNumberAttributeConverter;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;

@Entity
@Table(
        name = "guest_documents",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_guest_document_hotel_type_number_hash",
                        columnNames = {
                                "hotel_id",
                                "document_type",
                                "document_number_hash"
                        }
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class GuestDocumentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_id", nullable = false)
    ProfileEntity profile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hotel_id")
    HotelEntity hotel;

    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false)
    DocumentType documentType;

    @NotBlank
    @Convert(converter = DocumentNumberAttributeConverter.class)
    @Column(name = "document_number", nullable = false, length = 512)
    @Size(max = 50)
    String documentNumber;

    @Column(name = "document_number_hash", nullable = false, length = 64)
    String documentNumberHash;

    @Column(name = "issue_date")
    LocalDate issueDate;

    @Column(name = "expiry_date")
    LocalDate expiryDate;

    @Column(name = "issuing_authority", length = 100)
    @Size(max = 100)
    String issuingAuthority;

    @Convert(converter = DocumentNumberAttributeConverter.class)
    @Column(name = "record_number", length = 512)
    @Size(max = 20)
    String recordNumber;

    @PrePersist
    @PreUpdate
    void syncHotelFromProfile() {
        hotel = profile == null ? null : profile.getHotel();
    }
}
