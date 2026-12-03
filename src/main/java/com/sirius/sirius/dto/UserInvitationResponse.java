package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.Role;

import java.time.Instant;

public record UserInvitationResponse(
        Long id,
        Long hotelId,
        String fullName,
        String email,
        Role role,
        Instant createdAt,
        Instant expiresAt,
        Instant acceptedAt,
        Instant revokedAt,
        String inviteLink
) {
}