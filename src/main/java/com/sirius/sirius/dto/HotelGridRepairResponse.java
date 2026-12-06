package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.RoomUnavailabilityStatus;

import java.time.LocalDateTime;

public record HotelGridRepairResponse(
        Long id,
        RoomUnavailabilityStatus status,
        LocalDateTime startAt,
        LocalDateTime endAt,
        String reason,
        LocalDateTime completedAt
) {
}
