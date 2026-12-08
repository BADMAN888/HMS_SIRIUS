package com.sirius.sirius.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record HousekeepingChecklistItemUpdateRequest(
        @NotNull Boolean completed,
        @Size(max = 400) String notes
) {
}
