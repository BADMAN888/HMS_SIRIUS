package com.sirius.sirius.dto;

import java.time.LocalDateTime;

public record HousekeepingChecklistItemResponse(
        Long id,
        String title,
        boolean required,
        boolean completed,
        int sortOrder,
        String completedByName,
        LocalDateTime completedAt,
        String notes
) {
}
