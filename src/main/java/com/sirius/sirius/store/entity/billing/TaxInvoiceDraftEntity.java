package com.sirius.sirius.store.entity.billing;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import java.time.*;
import java.util.*;
@Entity @Table(name="tax_invoice_drafts") @Getter @Setter @NoArgsConstructor
public class TaxInvoiceDraftEntity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="document_id",nullable=false,unique=true) private Long documentId;
    @Column(name="seller_id",nullable=false) private Long sellerId;
    @Column(name="invoice_number",nullable=false,length=30) private String invoiceNumber;
    @Column(name="event_date",nullable=false) private LocalDate eventDate;
    @Column(name="event_year",nullable=false) private int eventYear;
    @Column(name="seller_vat_id",nullable=false,length=20) private String sellerVatId;
    @Column(name="buyer_vat_id",length=20) private String buyerVatId;
    @Column(name="created_at",nullable=false) private LocalDateTime createdAt;
    @ElementCollection
    @CollectionTable(name="tax_invoice_draft_codes",joinColumns=@JoinColumn(name="draft_id"))
    @MapKeyColumn(name="line_index")
    @Column(name="classification_code",nullable=false,length=30)
    private Map<Integer,String> codes=new HashMap<>();
}
