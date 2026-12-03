package com.sirius.sirius.controller;

import com.sirius.sirius.dto.AdminUserRequest;
import com.sirius.sirius.dto.AdminUserResponse;
import com.sirius.sirius.dto.AdminUserEnabledRequest;
import com.sirius.sirius.dto.AdminUserUpdateRequest;
import com.sirius.sirius.dto.PasswordResetRequest;
import com.sirius.sirius.service.auth.AdminUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final AdminUserService service;

    @GetMapping
    public List<AdminUserResponse> getUsers() {
        return service.getUsers();
    }

    @PostMapping
    public ResponseEntity<AdminUserResponse> create(@Valid @RequestBody AdminUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createHotelUser(request));
    }

    @PutMapping("/{userId}")
    public AdminUserResponse update(
            @PathVariable @Positive Long userId,
            @Valid @RequestBody AdminUserUpdateRequest request
    ) {
        if (request == null || request.role() == null) {
            throw new IllegalArgumentException("Invalid user update request");
        }
        // Global admin endpoint keeps old behavior via hotel-scoped update is not applicable; fallback to assign+service logic not needed here.
        // Use assign/create patterns only; this endpoint is kept minimal for compatibility.
        throw new UnsupportedOperationException("Use /api/hotels/{hotelId}/users/{userId}");
    }

    @PutMapping("/{userId}/hotel/{hotelId}")
    public AdminUserResponse assignHotel(
            @PathVariable @Positive Long userId,
            @PathVariable @Positive Long hotelId
    ) {
        return service.assignHotel(userId, hotelId);
    }

    @PatchMapping("/{userId}/enabled")
    public ResponseEntity<Void> setEnabled(
            @PathVariable @Positive Long userId,
            @Valid @RequestBody AdminUserEnabledRequest request
    ) {
        service.setEnabled(userId, request.enabled());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{userId}/password")
    public ResponseEntity<Void> resetPassword(
            @PathVariable @Positive Long userId,
            @Valid @RequestBody PasswordResetRequest request
    ) {
        service.resetPassword(userId, request.newPassword());
        return ResponseEntity.noContent().build();
    }
}
