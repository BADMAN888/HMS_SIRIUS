package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.Role;

import java.time.Instant;

public record MeResponse(
        Long id,
        String fullName,
        String email,
        Role role,
        Long hotelId,
        boolean enabled,
        Instant lastLoginAt
) {
}