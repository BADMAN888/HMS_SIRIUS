
package com.sirius.sirius.dto.auth;

import com.sirius.sirius.validation.PasswordAtMost72Bytes;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AuthRequest(
        @NotBlank
        @Email
        @Size(max = 254)
        String email,

        @NotBlank
        @Size(max = 255)
        @PasswordAtMost72Bytes
        String password
) {
}
