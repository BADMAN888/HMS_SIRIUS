package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import com.sirius.sirius.validation.PasswordAtMost72Bytes;

public record AdminUserRequest(
        @NotBlank @Size(max = 150) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 12, max = 255) @PasswordAtMost72Bytes String password,
        @NotNull @Positive Long hotelId,
        @NotNull Role role
) {}
