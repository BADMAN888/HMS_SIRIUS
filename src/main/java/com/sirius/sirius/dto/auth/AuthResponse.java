package com.sirius.sirius.dto.auth;

import com.fasterxml.jackson.annotation.JsonIgnore;

public record AuthResponse(
        String token,
        @JsonIgnore String refreshToken
) {
}
