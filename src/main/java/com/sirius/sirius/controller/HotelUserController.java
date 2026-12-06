package com.sirius.sirius.controller;

import com.sirius.sirius.dto.AdminUserRequest;
import com.sirius.sirius.dto.AdminUserResponse;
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
@RequestMapping("/api/hotels/{hotelId}/users")
@RequiredArgsConstructor
@Validated
public class HotelUserController {

    private final AdminUserService service;

    @GetMapping
    @PreAuthorize("@hotelAccess.canManageHotelUsers(#hotelId)")
    public List<AdminUserResponse> getUsers(@PathVariable @Positive Long hotelId) {
        return service.getHotelUsers(hotelId);
    }

    @PostMapping
    @PreAuthorize("@hotelAccess.canManageHotelUsers(#hotelId)")
    public ResponseEntity<AdminUserResponse> create(
            @PathVariable @Positive Long hotelId,
            @Valid @RequestBody AdminUserRequest request
    ) {
        AdminUserRequest normalized = new AdminUserRequest(
                request.fullName(),
                request.email(),
                request.password(),
                hotelId,
                request.role(),
                request.permissions()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createHotelUser(normalized));
    }

    @PutMapping("/{userId}")
    @PreAuthorize("@hotelAccess.canManageHotelUsers(#hotelId)")
    public AdminUserResponse update(
            @PathVariable @Positive Long hotelId,
            @PathVariable @Positive Long userId,
            @Valid @RequestBody AdminUserUpdateRequest request
    ) {
        return service.updateHotelUser(hotelId, userId, request);
    }

    @PutMapping("/{userId}/password")
    @PreAuthorize("@hotelAccess.canManageHotelUsers(#hotelId)")
    public ResponseEntity<Void> resetPassword(
            @PathVariable @Positive Long hotelId,
            @PathVariable @Positive Long userId,
            @Valid @RequestBody PasswordResetRequest request
    ) {
        // Service checks hotel scope for HOTEL_ADMIN; ADMIN allowed.
        service.resetPassword(userId, request.newPassword());
        return ResponseEntity.noContent().build();
    }
}