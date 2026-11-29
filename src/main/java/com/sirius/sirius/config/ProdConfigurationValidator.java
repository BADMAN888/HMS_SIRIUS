package com.sirius.sirius.config;

import org.springframework.context.annotation.Profile;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@Profile("prod")
public class ProdConfigurationValidator implements InitializingBean {
    private final Environment environment;

    public ProdConfigurationValidator(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        require("JWT_SECRET_BASE64", environment.getProperty("JWT_SECRET_BASE64"));
        require("SPRING_DATASOURCE_USERNAME (or DB_USERNAME)", firstConfigured(
                environment.getProperty("SPRING_DATASOURCE_USERNAME"), environment.getProperty("DB_USERNAME")));
        require("SPRING_DATASOURCE_PASSWORD (or DB_PASSWORD)", firstConfigured(
                environment.getProperty("SPRING_DATASOURCE_PASSWORD"), environment.getProperty("DB_PASSWORD")));
        require("APP_DATA_ENCRYPTION_KEY_BASE64", environment.getProperty("APP_DATA_ENCRYPTION_KEY_BASE64"));
        require("APP_DATA_ENCRYPTION_HASH_KEY_BASE64",
                environment.getProperty("APP_DATA_ENCRYPTION_HASH_KEY_BASE64"));
    }

    private void require(String variable, String value) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalStateException(variable + " must be configured when the prod profile is active");
        }
    }

    private String firstConfigured(String first, String fallback) {
        return StringUtils.hasText(first) ? first : fallback;
    }
}
