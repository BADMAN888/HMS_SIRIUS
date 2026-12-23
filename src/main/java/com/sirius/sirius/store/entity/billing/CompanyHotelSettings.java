package com.sirius.sirius.store.entity.billing;

import com.sirius.sirius.store.entity.hotel.HotelEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Entity @Table(name = "company_hotel_settings") @Getter @Setter
public class CompanyHotelSettings {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "company_id") private CompanyEntity company;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "hotel_id") private HotelEntity hotel;
    @Column(name = "credit_limit", precision = 12, scale = 2, nullable = false) private BigDecimal creditLimit = BigDecimal.ZERO;
    @Column(name = "auto_transfer", nullable = false) private boolean autoTransfer;
    @Column(name = "prepayment_required", nullable = false) private boolean prepaymentRequired;
    @Column(name = "prepayment_percentage", nullable = false, precision = 5, scale = 2) private BigDecimal prepaymentPercentage = BigDecimal.ZERO;
    @Column(name = "invoice_allowed", nullable = false) private boolean invoiceAllowed = true;
    @Column(name = "payment_term_days", nullable = false) private int paymentTermDays;
    @Enumerated(EnumType.STRING) @Column(name = "payment_method", length = 32)
    private com.sirius.sirius.store.enums.PaymentMethod paymentMethod;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "provider_id") private LegalEntityEntity provider;
}
