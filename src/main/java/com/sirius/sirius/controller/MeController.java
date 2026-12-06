package com.sirius.sirius.controller;

import com.sirius.sirius.dto.MeResponse;
import com.sirius.sirius.dto.OwnPasswordChangeRequest;
import com.sirius.sirius.service.auth.UserCredentialService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.enums.Permission;
import com.sirius.sirius.store.enums.Role;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.EnumSet;
import java.util.Set;

@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class MeController {
    private final UserCredentialService userCredentialService;

    @GetMapping
    public MeResponse me(@AuthenticationPrincipal UserEntity user) {
        Set<Permission> effectivePermissions = user.getRole() == Role.ADMIN
                ? EnumSet.allOf(Permission.class)
                : (user.getPermissions() != null && !user.getPermissions().isEmpty()
                    ? EnumSet.copyOf(user.getPermissions())
                    : Permission.defaultForRole(user.getRole()));
        return new MeResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.getHotel() == null ? null : user.getHotel().getId(),
                user.isEnabled(),
                user.getLastLoginAt(),
                effectivePermissions
        );
    }

    @PostMapping("/password")
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal UserEntity user,
            @Valid @RequestBody OwnPasswordChangeRequest request
    ) {
        userCredentialService.changeOwnPassword(user.getId(), request.currentPassword(), request.newPassword());
        return ResponseEntity.noContent().build();
    }
}
