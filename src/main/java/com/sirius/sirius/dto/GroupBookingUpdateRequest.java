package com.sirius.sirius.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record GroupBookingUpdateRequest(
        @NotBlank @Size(max = 100) String groupName,
        @Size(max = 150) String organizerName,
        @Size(max = 30) @Pattern(regexp = "^$|^\\+?[0-9]{7,15}$") String contactPhone,
        @Size(max = 100) @Email @Pattern(regexp = "^$|^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") String contactEmail,
        @NotNull LocalDateTime checkIn,
        @NotNull LocalDateTime checkOut,
        @Size(max = 1000) String notes,
        @Positive Long sourceCompanyId,
        @Positive Long operatorCompanyId,
        @Positive Long rateId,
        @Positive Long managerId,
        Integer adults,
        Integer children
) {}
