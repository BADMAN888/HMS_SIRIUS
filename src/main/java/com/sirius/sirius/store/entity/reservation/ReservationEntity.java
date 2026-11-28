
package com.sirius.sirius.store.entity.reservation;

import com.sirius.sirius.store.entity.billing.CompanyEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.billing.RateEntity;
import com.sirius.sirius.store.entity.hotel.RoomCategoryEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.enums.ReservationStatus;
import com.sirius.sirius.store.enums.ReservationCancellationReason;
import com.sirius.sirius.store.enums.TaxStatus;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "reservations")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ReservationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false, unique = true, length = 30)
    String confirmationNumber;

    @Column(name = "external_booking_number", length = 100)
    String externalBookingNumber;

    @Column(name = "booking_source", length = 100)
    String bookingSource;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_company_id")
    private CompanyEntity sourceCompany;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "operator_company_id")
    private CompanyEntity operatorCompany;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_booking_id")
    private GroupBookingEntity groupBooking;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    RoomEntity room;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_category_id", nullable = false)
    private RoomCategoryEntity paymentCategory;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rate_id", nullable = false)
    RateEntity rate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "primary_guest_id")
    ProfileEntity primaryGuest;

    @Column(name = "guest_name", length = 500)
    String guestName;

    @Column(name = "guest_phone", length = 30)
    String guestPhone;

    @Column(name = "guest_email", length = 100)
    String guestEmail;

    @Builder.Default
    @Column(name = "room_locked", nullable = false)
    boolean roomLocked = false;

    @ManyToMany
    @JoinTable(
            name = "reservation_guests",
            joinColumns = @JoinColumn(name = "reservation_id"),
            inverseJoinColumns = @JoinColumn(name = "guest_id")
    )
    @Builder.Default
    Set<ProfileEntity> guests = new HashSet<>();

    @Column(nullable = false, name = "check_in")
    LocalDateTime checkIn;

    @Column(name = "actual_check_in")
    LocalDateTime actualCheckIn;

    @Column(nullable = false, name = "check_out")
    LocalDateTime checkOut;

    @Column(nullable = false)
    Integer adults;

    @Column(nullable = false)
    Integer children;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    ReservationStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "tax_status", nullable = false, length = 20)
    @Builder.Default
    private TaxStatus taxStatus = TaxStatus.RESIDENT;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancellation_reason", length = 40)
    ReservationCancellationReason cancellationReason;

    @OneToMany(
            mappedBy = "reservation",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    @Builder.Default
    List<ReservationCommentEntity> comments = new ArrayList<>();

    @Column(nullable = false, name = "created_at")
    LocalDateTime createdAt;

    @Column(name = "cancelled_at")
    LocalDateTime cancelledAt;


    @OneToMany(mappedBy = "reservation")
    @Builder.Default
    List<FolioEntity> folios = new ArrayList<>();
}
