package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.HousekeepingLogEventType;

import java.time.LocalDateTime;

public record HousekeepingLogResponse(
        Long id,
        Long taskId,
        Long roomId,
        String roomNumber,
        Long staffId,
        String staffName,
        Long actorUserId,
        String actorEmail,
        HousekeepingLogEventType eventType,
        String previousState,
        String newState,
        String note,
        LocalDateTime occurredAt
) {
}
