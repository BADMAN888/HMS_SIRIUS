package com.sirius.sirius.controller;

import com.sirius.sirius.dto.HousekeepingChecklistItemResponse;
import com.sirius.sirius.dto.HousekeepingChecklistItemUpdateRequest;
import com.sirius.sirius.dto.HousekeepingDashboardResponse;
import com.sirius.sirius.dto.HousekeepingLogResponse;
import com.sirius.sirius.dto.HousekeepingPlanGenerateRequest;
import com.sirius.sirius.dto.HousekeepingPlanResponse;
import com.sirius.sirius.dto.HousekeepingStaffRequest;
import com.sirius.sirius.dto.HousekeepingStaffResponse;
import com.sirius.sirius.dto.HousekeepingTaskInspectRequest;
import com.sirius.sirius.dto.HousekeepingTaskResponse;
import com.sirius.sirius.dto.HousekeepingTaskUpdateRequest;
import com.sirius.sirius.service.hotel.HousekeepingChecklistService;
import com.sirius.sirius.service.hotel.HousekeepingLogService;
import com.sirius.sirius.service.hotel.HousekeepingService;
import com.sirius.sirius.service.hotel.HousekeepingStaffService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/housekeeping")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','MANAGER','RECEPTIONIST','HOUSEKEEPING') or hasAuthority('PERM_HOUSEKEEPING_ACCESS')")
public class HousekeepingController {

    private final HousekeepingService housekeepingService;
    private final HousekeepingStaffService staffService;
    private final HousekeepingChecklistService checklistService;
    private final HousekeepingLogService logService;

    @PreAuthorize("@hotelAccess.canAccessHousekeeping(#p0)")
    @GetMapping("/dashboard")
    public ResponseEntity<HousekeepingDashboardResponse> getDashboard(
            @RequestParam @Positive Long hotelId,
            @RequestParam(required = false) LocalDate date
    ) {
        return ResponseEntity.ok(housekeepingService.getDashboard(hotelId, date));
    }

    @PreAuthorize("@hotelAccess.canAccessHousekeeping(#p0)")
    @GetMapping("/plans")
    public ResponseEntity<HousekeepingPlanResponse> getPlan(
            @RequestParam @Positive Long hotelId,
            @RequestParam LocalDate date
    ) {
        return ResponseEntity.ok(housekeepingService.getPlan(hotelId, date));
    }

    @PreAuthorize("@hotelAccess.canAccessHousekeeping(#p0.hotelId())")
    @PostMapping("/plans/generate")
    public ResponseEntity<HousekeepingPlanResponse> generate(
            @Valid @RequestBody HousekeepingPlanGenerateRequest request
    ) {
        return ResponseEntity.ok(housekeepingService.generate(request));
    }

    @PatchMapping("/tasks/{taskId}")
    public ResponseEntity<HousekeepingTaskResponse> updateTask(
            @PathVariable @Positive Long taskId,
            @Valid @RequestBody HousekeepingTaskUpdateRequest request
    ) {
        return ResponseEntity.ok(housekeepingService.updateTask(taskId, request));
    }

    @PostMapping("/tasks/{taskId}/inspect")
    public ResponseEntity<HousekeepingTaskResponse> inspectTask(
            @PathVariable @Positive Long taskId,
            @Valid @RequestBody HousekeepingTaskInspectRequest request
    ) {
        return ResponseEntity.ok(housekeepingService.inspectTask(taskId, request));
    }

    @PatchMapping("/tasks/{taskId}/checklist/{itemId}")
    public ResponseEntity<HousekeepingChecklistItemResponse> updateChecklistItem(
            @PathVariable @Positive Long taskId,
            @PathVariable @Positive Long itemId,
            @Valid @RequestBody HousekeepingChecklistItemUpdateRequest request
    ) {
        return ResponseEntity.ok(checklistService.updateItem(taskId, itemId, request));
    }

    @PreAuthorize("@hotelAccess.canAccessHousekeeping(#p0)")
    @GetMapping("/staff")
    public ResponseEntity<List<HousekeepingStaffResponse>> getStaff(
            @RequestParam @Positive Long hotelId,
            @RequestParam(required = false) LocalDate date
    ) {
        return ResponseEntity.ok(staffService.getStaff(hotelId, date));
    }

    @PreAuthorize("@hotelAccess.canAccessHousekeeping(#p0)")
    @PostMapping("/staff")
    public ResponseEntity<HousekeepingStaffResponse> createStaff(
            @RequestParam @Positive Long hotelId,
            @Valid @RequestBody HousekeepingStaffRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(staffService.createStaff(hotelId, request));
    }

    @PreAuthorize("@hotelAccess.canAccessHousekeeping(#p0)")
    @PutMapping("/staff/{staffId}")
    public ResponseEntity<HousekeepingStaffResponse> updateStaff(
            @RequestParam @Positive Long hotelId,
            @PathVariable @Positive Long staffId,
            @Valid @RequestBody HousekeepingStaffRequest request
    ) {
        return ResponseEntity.ok(staffService.updateStaff(hotelId, staffId, request));
    }

    @PreAuthorize("@hotelAccess.canAccessHousekeeping(#p0)")
    @PatchMapping("/staff/{staffId}/availability")
    public ResponseEntity<HousekeepingStaffResponse> setStaffAvailability(
            @RequestParam @Positive Long hotelId,
            @PathVariable @Positive Long staffId,
            @RequestParam boolean available
    ) {
        return ResponseEntity.ok(staffService.setAvailability(hotelId, staffId, available));
    }

    @PreAuthorize("@hotelAccess.canAccessHousekeeping(#p0)")
    @GetMapping("/logs")
    public ResponseEntity<List<HousekeepingLogResponse>> getHotelLogs(
            @RequestParam @Positive Long hotelId
    ) {
        return ResponseEntity.ok(logService.getHotelLogs(hotelId));
    }

    @GetMapping("/tasks/{taskId}/logs")
    public ResponseEntity<List<HousekeepingLogResponse>> getTaskLogs(
            @PathVariable @Positive Long taskId
    ) {
        return ResponseEntity.ok(logService.getTaskLogs(taskId));
    }
}
