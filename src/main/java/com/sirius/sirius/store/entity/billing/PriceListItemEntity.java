package com.sirius.sirius.store.entity.billing;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;

@Entity
@Table(
        name = "price_list_items",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_price_list_item_facility",
                        columnNames = {"price_list_id", "facility_id"}
                )
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PriceListItemEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "price_list_id", nullable = false)
    PriceListEntity priceList;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    FacilityEntity facility;

    @Column(nullable = false, precision = 12, scale = 2)
    BigDecimal price;
}
