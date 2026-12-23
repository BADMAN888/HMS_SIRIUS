package com.sirius.sirius.service;

import com.sirius.sirius.dto.CompanyFinanceDtos.SettingsRequest;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;

class CompanySettingsValidationTest {
    @Test
    void validatesFinancialBoundaries() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertThat(validator.validate(new SettingsRequest(new BigDecimal("0"), false, 1L,
                    true, new BigDecimal("100"), true, 0, null))).isEmpty();
            var invalid = new SettingsRequest(new BigDecimal("-1"), false, 1L,
                    true, new BigDecimal("101"), true, -1, null);
            assertThat(validator.validate(invalid)).extracting(v -> v.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("creditLimit", "prepaymentPercentage", "paymentTermDays");
        }
    }

    @Test
    void validatesIbanChecksum() {
        assertThat(LegalEntityBankAccountService.validIban("UA213223130000026007233566001")).isTrue();
        assertThat(LegalEntityBankAccountService.validIban("UA223223130000026007233566001")).isFalse();
    }
}
