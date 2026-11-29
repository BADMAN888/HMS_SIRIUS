package com.sirius.sirius.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class ProdConfigurationValidatorTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
            .withUserConfiguration(ValidatorTestConfig.class);

    @Test
    void prodContextLoadsWhenJwtAndDatasourceCredentialsAreConfigured() {
        runner.withPropertyValues(
                        "JWT_SECRET_BASE64=dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQ=",
                        "DB_USERNAME=hotel-user",
                        "DB_PASSWORD=secret",
                        "APP_DATA_ENCRYPTION_KEY_BASE64=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
                        "APP_DATA_ENCRYPTION_HASH_KEY_BASE64=YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU2Nzg=")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void prodContextFailsWhenRequiredCredentialsAreMissing() {
        runner.run(context -> assertThat(context)
                .hasFailed()
                .getFailure()
                .hasMessageContaining("JWT_SECRET_BASE64"));
    }

    @Test
    void prodContextFailsWhenDocumentEncryptionKeysAreMissing() {
        runner.withPropertyValues(
                        "JWT_SECRET_BASE64=dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQ=",
                        "DB_USERNAME=hotel-user",
                        "DB_PASSWORD=secret")
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .hasMessageContaining("APP_DATA_ENCRYPTION_KEY_BASE64"));
    }

    @Test
    void prodContextRequiresSeparateHashKey() {
        runner.withPropertyValues(
                        "JWT_SECRET_BASE64=dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQ=",
                        "DB_USERNAME=hotel-user",
                        "DB_PASSWORD=secret",
                        "APP_DATA_ENCRYPTION_KEY_BASE64=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .hasMessageContaining("APP_DATA_ENCRYPTION_HASH_KEY_BASE64"));
    }

    @Configuration(proxyBeanMethods = false)
    static class ValidatorTestConfig {
        @Bean
        ProdConfigurationValidator prodConfigurationValidator(org.springframework.core.env.Environment environment) {
            return new ProdConfigurationValidator(environment);
        }
    }
}
