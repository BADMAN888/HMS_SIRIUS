package com.sirius.sirius.dto;

import java.util.List;

public record HousekeepingDashboardResponse(
        long totalRooms,
        long dirtyRooms,
        long cleaningRooms,
        long awaitingInspectionRooms,
        long readyRooms,
        long repairRooms,
        long totalTasksToday,
        long completedTasksToday,
        long overdueTasksToday,
        List<HousekeepingTaskResponse> urgentTasks
) {
}
