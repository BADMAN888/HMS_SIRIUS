package com.sirius.sirius.store.entity.billing;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "folio_documents")
@Getter
@Setter
@NoArgsConstructor
public class FolioDocumentEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "hotel_id", nullable = false) private Long hotelId;
    @Column(name = "folio_id", nullable = false) private Long folioId;
    @Column(name = "seller_id") private Long sellerId;
    @Column(name = "seller_name", nullable = false, length = 500) private String sellerName;
    @Column(name = "seller_edrpou", nullable = false, length = 8) private String sellerEdrpou;
    @Column(name = "bank_details", length = 500) private String bankDetails;
    @Column(name = "buyer_name", nullable = false, length = 500) private String buyerName;
    @Column(name = "buyer_identifier", length = 100) private String buyerIdentifier;
    @Column(name = "issued_at", nullable = false) private LocalDateTime issuedAt;
    @Column(nullable = false, length = 20) private String status;
    @Column(name = "void_reason", length = 500) private String voidReason;
    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2) private BigDecimal totalAmount;
    @Column(name = "net_amount", nullable = false, precision = 12, scale = 2) private BigDecimal netAmount;
    @Column(name = "tax_amount", nullable = false, precision = 12, scale = 2) private BigDecimal taxAmount;
    @ElementCollection
    @CollectionTable(name = "folio_document_lines", joinColumns = @JoinColumn(name = "document_id"))
    @OrderColumn(name = "line_index")
    private List<Line> lines = new ArrayList<>();
    @ElementCollection
    @CollectionTable(name = "folio_document_taxes", joinColumns = @JoinColumn(name = "document_id"))
    @OrderColumn(name = "tax_index")
    private List<Tax> taxes = new ArrayList<>();

    @Embeddable @Getter @Setter @NoArgsConstructor
    public static class Tax {
        @Column(name = "line_index", nullable = false) private int lineIndex;
        @Column(name = "tax_name", nullable = false, length = 120) private String taxName;
        @Enumerated(EnumType.STRING) @Column(name = "tax_type", nullable = false, length = 30)
        private com.sirius.sirius.store.enums.TaxType taxType;
        @Enumerated(EnumType.STRING) @Column(name = "calculation_method", nullable = false, length = 30)
        private com.sirius.sirius.store.enums.TaxCalculationMethod calculationMethod;
        @Column(nullable = false, precision = 12, scale = 4) private BigDecimal rate;
        @Column(name = "base_amount", nullable = false, precision = 12, scale = 2) private BigDecimal baseAmount;
        @Column(name = "tax_amount", nullable = false, precision = 12, scale = 2) private BigDecimal taxAmount;
    }

    @Embeddable
    @Getter @Setter @NoArgsConstructor
    public static class Line {
        @Column(nullable = false, length = 255) private String name;
        @Column(name = "service_date", nullable = false) private LocalDate serviceDate;
        @Column(nullable = false, precision = 10, scale = 3) private BigDecimal quantity;
        @Column(name = "unit_price", nullable = false, precision = 12, scale = 2) private BigDecimal unitPrice;
        @Column(name = "net_amount", nullable = false, precision = 12, scale = 2) private BigDecimal netAmount;
        @Column(name = "tax_amount", nullable = false, precision = 12, scale = 2) private BigDecimal taxAmount;
        @Column(nullable = false, precision = 12, scale = 2) private BigDecimal amount;
    }
}
