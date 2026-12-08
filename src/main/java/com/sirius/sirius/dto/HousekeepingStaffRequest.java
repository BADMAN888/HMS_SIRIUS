package com.sirius.sirius.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record HousekeepingStaffRequest(
        @NotBlank @Size(max = 150) String fullName,
        @Size(max = 30) String phone,
        @Positive Long userId,
        Boolean available,
        Boolean active,
        @Size(max = 300) String notes
) {
}
