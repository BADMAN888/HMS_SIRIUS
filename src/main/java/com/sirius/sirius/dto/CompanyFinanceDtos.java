package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.ReservationStatus;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class CompanyFinanceDtos {
    private CompanyFinanceDtos() {}
    public record CardUpdate(@Size(max=5000) String note, @Size(max=255) String name,
            com.sirius.sirius.store.enums.CompanyType companyType, @Size(max=500) String website,
            @Pattern(regexp="^[a-zA-Z]{2,8}(-[a-zA-Z0-9]{1,8})*$") @Size(max=35) String defaultLanguage) {}
    public record SettingsRequest(@NotNull @DecimalMin("0") @Digits(integer=10, fraction=2) BigDecimal creditLimit,
                                  boolean autoTransfer, @NotNull @Positive Long providerId,
                                  Boolean prepaymentRequired, @DecimalMin("0") @DecimalMax("100") @Digits(integer=3, fraction=2) BigDecimal prepaymentPercentage,
                                  Boolean invoiceAllowed, @Min(0) Integer paymentTermDays,
                                  com.sirius.sirius.store.enums.PaymentMethod paymentMethod) {
        public SettingsRequest(BigDecimal creditLimit, boolean autoTransfer, Long providerId) {
            this(creditLimit, autoTransfer, providerId, null, null, null, null, null);
        }
    }
    public record Settings(Long hotelId, BigDecimal creditLimit, boolean autoTransfer, Long providerId,
                           Long folioId, BigDecimal balance, BigDecimal availableCredit, boolean prepaymentRequired,
                           BigDecimal prepaymentPercentage, boolean invoiceAllowed, int paymentTermDays,
                           com.sirius.sirius.store.enums.PaymentMethod paymentMethod) {}
    public record TransferRequest(@NotEmpty List<@Positive Long> accrualIds) {}
    public record History(Long id, String userName, String field, String oldValue, String newValue, LocalDateTime changedAt) {}
    public record Booking(Long id, String confirmationNumber, Long hotelId, LocalDateTime checkIn,
                          LocalDateTime checkOut, ReservationStatus status, Long groupId, String groupName) {}
    public record Group(Long id, String reference, String name, LocalDateTime checkIn, LocalDateTime checkOut) {}
    public record Charge(Long id, Long reservationId, Long folioId, String name, java.time.LocalDate serviceDate, BigDecimal amount) {}
    public record Account(Long id, String status, BigDecimal total, BigDecimal paid, BigDecimal balance, LocalDateTime createdAt) {}
    public record Transfer(Long id, Long accrualId, Long reservationId, Long fromFolioId, Long toFolioId,
                           LocalDateTime transferredAt, boolean automatic, boolean returned) {}
}
