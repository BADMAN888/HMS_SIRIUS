package com.sirius.sirius.store.entity.hotel;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "hotel_document_templates",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_hotel_doc_template",
                        columnNames = {"hotel_id", "template_key"}
                )
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class HotelDocumentTemplateEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hotel_id", nullable = false)
    HotelEntity hotel;

    @Column(name = "template_key", nullable = false, length = 50)
    String templateKey;

    @Column(nullable = false, length = 150)
    String title;

    @Column(length = 255)
    String subject;

    @Column(name = "header_text", columnDefinition = "TEXT")
    String headerText;

    @Column(name = "body_text", columnDefinition = "TEXT")
    String bodyText;

    @Column(name = "footer_text", columnDefinition = "TEXT")
    String footerText;

    @Column(name = "updated_at", nullable = false)
    LocalDateTime updatedAt;
}
