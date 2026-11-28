package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.TaxStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.Set;

public record GroupBookingRoomAddRequest(
        @NotNull @Positive Long roomId,
        @NotNull @Positive Long rateId,
        @NotNull @Positive Long paymentCategoryId,
        @Positive Long primaryGuestId,
        Set<@NotNull @Positive Long> guestIds,
        @NotNull @Positive Integer adults,
        @NotNull @PositiveOrZero Integer children,
        boolean roomLocked,
        @Size(max = 500) String guestName,
        @NotNull LocalDateTime checkIn,
        @NotNull @Future LocalDateTime checkOut,
        TaxStatus taxStatus,
        @Positive Long sourceCompanyId,
        @Positive Long operatorCompanyId,
        @Size(max = 100) String bookingSource,
        @Size(max = 1000) String comment
) {}
