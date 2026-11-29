package com.sirius.sirius.dto;

import com.sirius.sirius.validation.PasswordAtMost72Bytes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordResetRequest(
        @NotBlank @Size(min = 12, max = 255) @PasswordAtMost72Bytes String newPassword
) {
}
