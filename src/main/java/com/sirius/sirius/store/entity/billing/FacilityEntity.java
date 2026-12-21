package com.sirius.sirius.store.entity.billing;

import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.enums.TaxStatus;
import com.sirius.sirius.store.enums.ServiceCategory;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "facilities")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class FacilityEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hotel_id", nullable = false)
    HotelEntity hotel;

    @Column(nullable = false, length = 255)
    String name;

    @Column(length = 1000)
    String description;

    @Column(nullable = false, length = 30)
    String unit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    FacilityType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "tax_status", length = 30)
    TaxStatus taxStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "service_category", length = 40)
    ServiceCategory category;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "facility_tax_rates",
            joinColumns = @JoinColumn(name = "facility_id"),
            inverseJoinColumns = @JoinColumn(name = "tax_rate_id")
    )
    @Builder.Default
    Set<TaxRateEntity> taxRates = new HashSet<>();

    public boolean isTouristTax() {
        return type == FacilityType.TOURIST_TAX
                || (type == FacilityType.TAX && (taxStatus == TaxStatus.RESIDENT || taxStatus == TaxStatus.NON_RESIDENT));
    }

    @Column(nullable = false)
    boolean active;
}
