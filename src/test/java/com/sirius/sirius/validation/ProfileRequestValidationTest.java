package com.sirius.sirius.validation;

import com.sirius.sirius.dto.ProfileRequest;
import com.sirius.sirius.store.enums.Gender;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileRequestValidationTest {
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void acceptsStandardEmailAndInternationalPhoneNumber() {
        ProfileRequest request = new ProfileRequest("Ivan", "Test", null, "+380991110001",
                "ivan@example.com", Gender.MALE, LocalDate.of(1990, 1, 1), null,
                null, null, null, false, false, 1L);

        assertThat(validator.validate(request)).isEmpty();
    }
}
