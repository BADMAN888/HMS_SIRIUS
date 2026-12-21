package com.sirius.sirius.store.entity.billing;

import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.AccrualSource;
import com.sirius.sirius.store.enums.ComponentPriceSource;
import com.sirius.sirius.store.enums.ComponentQuantityBasis;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "accruals")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AccrualEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hotel_id", nullable = false)
    HotelEntity hotel;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reservation_id")
    ReservationEntity reservation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipient_id")
    CustomerEntity recipient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "folio_id")
    FolioEntity folio;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "facility_id")
    FacilityEntity facility;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_component_id")
    ServiceComponentEntity serviceComponent;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_rate_component_id")
    ServiceComponentEntity sourceRateComponent;

    @Column(name = "included_component")
    @Builder.Default
    boolean includedComponent = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "component_price_source", length = 30)
    ComponentPriceSource componentPriceSource;

    @Enumerated(EnumType.STRING)
    @Column(name = "component_quantity_basis", length = 40)
    ComponentQuantityBasis componentQuantityBasis;

    @Column(name = "component_multiplier", precision = 10, scale = 3)
    BigDecimal componentMultiplier;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reversal_of_id")
    AccrualEntity reversalOf;

    @Column(nullable = false)
    @Builder.Default
    boolean reversed = false;

    @Column(nullable = false, length = 255)
    String name;

    @Column(nullable = false, precision = 12, scale = 2)
    BigDecimal unitPrice;

    @Column(nullable = false, precision = 10, scale = 3)
    BigDecimal quantity;

    @Column(nullable = false, precision = 12, scale = 2)
    BigDecimal amount;

    @Column(name = "net_amount", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    BigDecimal netAmount = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    BigDecimal taxAmount = BigDecimal.ZERO;

    @OneToMany(mappedBy = "accrual", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    List<AccrualTaxEntity> taxes = new ArrayList<>();

    @Column(nullable = false, name = "service_date")
    LocalDate serviceDate;

    @Column(nullable = false, name = "accrued_at")
    LocalDateTime accruedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", length = 20)
    @Builder.Default
    AccrualSource source = AccrualSource.MANUAL;

    @Column(name = "idempotency_key", length = 64)
    String idempotencyKey;

    @Column(name = "idempotency_hash", length = 64)
    String idempotencyHash;

    @PrePersist
    void prePersist() {
        if (accruedAt == null) {
            accruedAt = LocalDateTime.now();
        }
        if (netAmount == null) {
            netAmount = amount != null ? amount : BigDecimal.ZERO;
        }
        if (taxAmount == null) {
            taxAmount = BigDecimal.ZERO;
        }
    }

    public boolean isActive() {
        return !reversed && reversalOf == null;
    }
}
