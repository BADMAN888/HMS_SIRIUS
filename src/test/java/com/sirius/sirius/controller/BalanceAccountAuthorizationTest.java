package com.sirius.sirius.controller;

import com.sirius.sirius.service.billing.BalanceAccountService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;

class BalanceAccountAuthorizationTest {
    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void hotelUserCannotManuallyRefundOrDebitBalance() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext(TestConfig.class)) {
            BalanceAccountController controller = context.getBean(BalanceAccountController.class);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "hotel-user", "", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
            var request = new BalanceAccountController.BalanceOperationRequest(
                    new BigDecimal("10.00"), "Причина", "request-1", null, null);

            assertThrows(AccessDeniedException.class, () -> controller.refund(1L, request));
            assertThrows(AccessDeniedException.class, () -> controller.debit(1L, request));
        }
    }

    @Configuration
    @EnableMethodSecurity
    static class TestConfig {
        @Bean
        BalanceAccountService balanceAccountService() {
            return org.mockito.Mockito.mock(BalanceAccountService.class);
        }

        @Bean(name = "hotelAccess")
        com.sirius.sirius.security.HotelAccessService hotelAccess() {
            return org.mockito.Mockito.mock(com.sirius.sirius.security.HotelAccessService.class);
        }

        @Bean
        BalanceAccountController balanceAccountController(BalanceAccountService service) {
            return new BalanceAccountController(service);
        }
    }
}
