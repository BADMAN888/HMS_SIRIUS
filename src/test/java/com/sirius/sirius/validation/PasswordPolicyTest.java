package com.sirius.sirius.validation;

import com.sirius.sirius.dto.AdminUserRequest;
import com.sirius.sirius.dto.auth.RegisterRequest;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordPolicyTest {
    @Test
    void registrationRequiresAtLeastTwelveCharactersAndNoMoreThan72Utf8Bytes() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(new RegisterRequest("user@example.test", "long-password-123")).isEmpty());
            assertFalse(validator.validate(new RegisterRequest("user@example.test", "short")).isEmpty());
            assertFalse(validator.validate(new RegisterRequest("user@example.test", "я".repeat(37))).isEmpty());
        }
    }

    @Test
    void adminUserPasswordIsLimitedByUtf8Bytes() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            AdminUserRequest request = new AdminUserRequest("Hotel User", "user@example.test",
                    "я".repeat(37), 1L, com.sirius.sirius.store.enums.Role.RECEPTIONIST);
            assertFalse(validator.validate(request).isEmpty());
        }
    }
}
