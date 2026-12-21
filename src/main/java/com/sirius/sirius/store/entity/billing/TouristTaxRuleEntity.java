package com.sirius.sirius.store.entity.billing;
import com.sirius.sirius.store.enums.TaxStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import java.time.LocalDate;
import java.math.BigDecimal;
@Entity @Table(name = "tourist_tax_rules") @Getter @Setter @NoArgsConstructor
public class TouristTaxRuleEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "hotel_id", nullable = false) private Long hotelId;
    @Column(name = "tax_rate_id", nullable = false) private Long taxRateId;
    @Enumerated(EnumType.STRING) @Column(name = "tax_status", nullable = false, length = 30) private TaxStatus taxStatus;
    @Enumerated(EnumType.STRING) @Column(name = "quantity_basis", nullable = false, length = 30) private TouristQuantityBasis quantityBasis;
    @Column(name = "valid_from", nullable = false) private LocalDate validFrom;
    @Column(name = "valid_to") private LocalDate validTo;
    @Column(name = "base_amount", precision = 12, scale = 2) private BigDecimal baseAmount;
    @Column(nullable = false) private boolean active;
    public enum TouristQuantityBasis { ADULTS, GUESTS }
}
