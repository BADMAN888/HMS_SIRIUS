package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.Permission;
import com.sirius.sirius.store.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record AdminUserUpdateRequest(
        @NotBlank @Size(max = 150) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull Role role,
        @NotNull Boolean enabled,
        Set<Permission> permissions
) {
    public AdminUserUpdateRequest(String fullName, String email, Role role, Boolean enabled) {
        this(fullName, email, role, enabled, null);
    }
}