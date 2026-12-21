package com.sirius.sirius.service;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class LegalEntityBankAccountServiceTest {
    @Test
    void validatesIbanChecksum() {
        assertThat(LegalEntityBankAccountService.validIban("GB82WEST12345698765432")).isTrue();
        assertThat(LegalEntityBankAccountService.validIban("GB83WEST12345698765432")).isFalse();
        assertThat(LegalEntityBankAccountService.validIban("invalid")).isFalse();
    }
}
