package com.sirius.sirius.dto;

public record HousekeepingStaffResponse(
        Long id,
        Long hotelId,
        Long userId,
        String userEmail,
        String fullName,
        String phone,
        boolean available,
        boolean active,
        String notes,
        long activeTasksCount,
        long completedTasksCount,
        int workloadMinutes
) {
}
