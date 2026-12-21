package com.sirius.sirius.store.entity.billing;

import com.sirius.sirius.store.enums.TaxCalculationMethod;
import com.sirius.sirius.store.enums.TaxType;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;

@Entity
@Table(name = "accrual_taxes")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AccrualTaxEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "accrual_id", nullable = false)
    AccrualEntity accrual;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tax_rate_id")
    TaxRateEntity taxRate;

    @Column(name = "tax_name", nullable = false, length = 120)
    String taxName;

    @Enumerated(EnumType.STRING)
    @Column(name = "tax_type", nullable = false, length = 30)
    TaxType taxType;

    @Enumerated(EnumType.STRING)
    @Column(name = "calculation_method", nullable = false, length = 30)
    TaxCalculationMethod calculationMethod;

    @Column(nullable = false, precision = 12, scale = 4)
    BigDecimal rate;

    @Column(name = "base_amount", nullable = false, precision = 12, scale = 2)
    BigDecimal baseAmount;

    @Column(name = "tax_amount", nullable = false, precision = 12, scale = 2)
    BigDecimal taxAmount;

    @Column(nullable = false)
    @Builder.Default
    boolean inclusive = true;
}
