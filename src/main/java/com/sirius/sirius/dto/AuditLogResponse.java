package com.sirius.sirius.dto;

import java.time.Instant;

public record AuditLogResponse(
        Long id,
        Instant occurredAt,
        Long actorUserId,
        String actorEmail,
        String actorRole,
        Long hotelId,
        String action,
        String targetType,
        String targetId,
        String details,
        String ipAddress
) {
}