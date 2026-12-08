package com.sirius.sirius.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record HousekeepingTaskInspectRequest(
        @NotNull Boolean approved,
        @Size(max = 500) String rejectionReason,
        @Size(max = 500) String inspectionNotes
) {
}
