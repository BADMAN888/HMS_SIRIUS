package com.sirius.sirius.store.entity.billing;

import com.sirius.sirius.store.entity.hotel.HotelEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;

@Entity
@Table(
        name = "price_lists",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_price_list_hotel_name",
                        columnNames = {"hotel_id", "name"}
                )
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PriceListEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hotel_id", nullable = false)
    HotelEntity hotel;

    @Column(nullable = false, length = 100)
    String name;

    @Column(length = 500)
    String description;

    @Column(nullable = false, length = 3)
    String currency;

    @Column(name = "base_price", nullable = false, precision = 12, scale = 2)
    BigDecimal basePrice;

    @Column(nullable = false)
    boolean active;
}
