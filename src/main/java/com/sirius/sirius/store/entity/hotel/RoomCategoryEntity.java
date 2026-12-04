package com.sirius.sirius.store.entity.hotel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;


import java.math.BigDecimal;

@Entity
@Table(name = "room_categories")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RoomCategoryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "name", nullable = false, length = 20)
    String name;

    @Column(name = "description", length = 100)
    String description;

    @Column(name = "count_of_beds")
    int countOfBeds;

    @Column(name = "area_sqm", precision = 6, scale = 2)
    BigDecimal areaSqm;

    @Column(name = "max_adults", nullable = false)
    int maxAdults = 2;

    @Column(name = "max_children", nullable = false)
    int maxChildren = 1;

    @Column(name = "bed_type", length = 50)
    String bedType;

    @Column(name = "amenities", length = 500)
    String amenities;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hotel_id", nullable = false)
    HotelEntity hotel;
}