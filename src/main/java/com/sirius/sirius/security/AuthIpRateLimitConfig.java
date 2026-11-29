package com.sirius.sirius.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class AuthIpRateLimitConfig {
    @Bean
    AuthIpRateLimitFilter authIpRateLimitFilter(SecurityErrorResponseWriter writer, Clock clock,
                                                 @Value("${app.auth.rate-limit.max-requests:10}") int maxRequests,
                                                 @Value("${app.auth.rate-limit.window:1m}") Duration window) {
        return new AuthIpRateLimitFilter(writer, clock, maxRequests, window);
    }

    @Bean
    FilterRegistrationBean<AuthIpRateLimitFilter> authIpRateLimitFilterServletRegistration(
            AuthIpRateLimitFilter filter) {
        FilterRegistrationBean<AuthIpRateLimitFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
