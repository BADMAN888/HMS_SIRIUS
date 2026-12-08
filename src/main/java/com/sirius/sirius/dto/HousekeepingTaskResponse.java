package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.HousekeepingTaskStatus;
import com.sirius.sirius.store.enums.HousekeepingTaskType;
import com.sirius.sirius.store.enums.RoomStatus;

import java.time.LocalDateTime;
import java.util.List;

public record HousekeepingTaskResponse(
        Long id,
        Long roomId,
        String roomNumber,
        Integer floor,
        String building,
        RoomStatus roomStatus,
        boolean roomClean,
        Long departureReservationId,
        String departureGuest,
        LocalDateTime checkOutAt,
        Long arrivalReservationId,
        String arrivalGuest,
        LocalDateTime checkInAt,
        HousekeepingTaskType taskType,
        HousekeepingTaskStatus status,
        int attendantNumber,
        Long assignedStaffId,
        String assignedStaffName,
        int priority,
        Integer manualPriority,
        int estimatedMinutes,
        String notes,
        boolean overdue,
        LocalDateTime dueAt,
        LocalDateTime startedAt,
        LocalDateTime cleanedAt,
        LocalDateTime inspectedAt,
        String cleanedByName,
        String inspectedByName,
        String inspectionNotes,
        String rejectionReason,
        int attemptCount,
        LocalDateTime completedAt,
        int checklistCompletedCount,
        int checklistTotalCount,
        List<HousekeepingChecklistItemResponse> checklistItems
) {
    public HousekeepingTaskResponse(
            Long id,
            Long roomId,
            String roomNumber,
            Integer floor,
            RoomStatus roomStatus,
            boolean roomClean,
            Long departureReservationId,
            String departureGuest,
            LocalDateTime checkOutAt,
            Long arrivalReservationId,
            String arrivalGuest,
            LocalDateTime checkInAt,
            HousekeepingTaskType taskType,
            HousekeepingTaskStatus status,
            int attendantNumber,
            int priority,
            int estimatedMinutes,
            String notes,
            LocalDateTime completedAt
    ) {
        this(
                id, roomId, roomNumber, floor, null, roomStatus, roomClean,
                departureReservationId, departureGuest, checkOutAt,
                arrivalReservationId, arrivalGuest, checkInAt,
                taskType, status, attendantNumber, null, null,
                priority, null, estimatedMinutes, notes, false, null,
                null, null, null, null, null, null, null, 1, completedAt,
                0, 0, List.of()
        );
    }
}
