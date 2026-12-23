package com.sirius.sirius.store.entity.billing;

import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.reservation.GroupBookingEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.FolioStatus;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "folios")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class FolioEntity {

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
    @JoinColumn(name = "group_booking_id")
    GroupBookingEntity groupBooking;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipient_id")
    CustomerEntity recipient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payer_id")
    CustomerEntity payer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id")
    CompanyEntity company;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_provider_id")
    LegalEntityEntity serviceProvider;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    FolioStatus status;

    @Column(nullable = false, precision = 12, scale = 2, name = "total_amount")
    BigDecimal totalAmount;

    @Column(nullable = false, precision = 12, scale = 2, name = "paid_amount")
    BigDecimal paidAmount;

    @Column(nullable = false, updatable = false, name = "created_at")
    LocalDateTime createdAt;

    @Column(name = "closed_at")
    LocalDateTime closedAt;

    @OneToMany(
            mappedBy = "folio",
            cascade = {CascadeType.PERSIST, CascadeType.MERGE}
    )
    @Builder.Default
    List<AccrualEntity> accruals = new ArrayList<>();

    @OneToMany(
            mappedBy = "folio",
            cascade = {CascadeType.PERSIST, CascadeType.MERGE}
    )
    @Builder.Default
    List<PaymentEntity> payments = new ArrayList<>();

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }

        if (status == null) {
            status = FolioStatus.OPEN;
        }

        if (totalAmount == null) {
            totalAmount = BigDecimal.ZERO;
        }

        if (paidAmount == null) {
            paidAmount = BigDecimal.ZERO;
        }
    }

    public void recalculateTotalAmount() {
        totalAmount = accruals.stream()
                .filter(accrual -> !accrual.isReversed()
                        && accrual.getReversalOf() == null)
                .map(AccrualEntity::getAmount)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public void addPayment(PaymentEntity payment) {
        if (payment == null) {
            throw new IllegalArgumentException(
                    "Payment must not be null"
            );
        }

        if (payments == null) {
            payments = new ArrayList<>();
        }

        payment.setFolio(this);
        payments.add(payment);

        recalculatePaidAmount();
    }

    public void recalculatePaidAmount() {
        paidAmount = payments.stream()
                .map(PaymentEntity::getAmount)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal getBalance() {
        return totalAmount.subtract(paidAmount);
    }
}
