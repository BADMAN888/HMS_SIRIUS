package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.Permission;
import com.sirius.sirius.store.enums.Role;

import java.time.Instant;
import java.util.Set;

public record MeResponse(
        Long id,
        String fullName,
        String email,
        Role role,
        Long hotelId,
        boolean enabled,
        Instant lastLoginAt,
        Set<Permission> permissions
) {
}