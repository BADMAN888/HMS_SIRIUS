package com.sirius.sirius.store.entity.billing;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import java.time.LocalDate;

@Entity @Table(name = "journal_entries") @Getter @Setter @NoArgsConstructor
public class JournalEntryEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "hotel_id", nullable = false) private Long hotelId;
    @Column(name = "legal_entity_id", nullable = false) private Long legalEntityId;
    @Column(name = "entry_date", nullable = false) private LocalDate entryDate;
    @Column(nullable = false, length = 500) private String description;
    @Column(name = "document_id") private Long documentId;
    @Column(name = "payment_id") private Long paymentId;
    @Column(name = "reversal_of_id") private Long reversalOfId;
}
