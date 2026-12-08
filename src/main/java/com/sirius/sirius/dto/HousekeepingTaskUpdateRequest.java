package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.HousekeepingTaskStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record HousekeepingTaskUpdateRequest(
        @Min(0) int attendantNumber,
        @NotNull HousekeepingTaskStatus status,
        @Size(max = 500) String notes,
        @Positive Long assignedStaffId,
        @Min(1) Integer manualPriority
) {
    public HousekeepingTaskUpdateRequest(int attendantNumber, HousekeepingTaskStatus status, String notes) {
        this(attendantNumber, status, notes, null, null);
    }
}
