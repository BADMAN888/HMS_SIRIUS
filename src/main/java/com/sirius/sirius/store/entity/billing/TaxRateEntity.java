package com.sirius.sirius.store.entity.billing;

import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.enums.TaxBaseType;
import com.sirius.sirius.store.enums.TaxCalculationMethod;
import com.sirius.sirius.store.enums.TaxType;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "tax_rates")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class TaxRateEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hotel_id", nullable = false)
    HotelEntity hotel;

    @Column(nullable = false, length = 120)
    String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "tax_type", nullable = false, length = 30)
    TaxType taxType;

    @Enumerated(EnumType.STRING)
    @Column(name = "calculation_method", nullable = false, length = 30)
    TaxCalculationMethod calculationMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "base_type", nullable = false, length = 30)
    @Builder.Default
    TaxBaseType baseType = TaxBaseType.NET_PRICE;

    @Column(nullable = false, precision = 12, scale = 4)
    BigDecimal rate;

    @Column(nullable = false)
    @Builder.Default
    boolean inclusive = true;

    @Column(nullable = false)
    @Builder.Default
    boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
