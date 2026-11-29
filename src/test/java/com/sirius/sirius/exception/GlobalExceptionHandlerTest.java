package com.sirius.sirius.exception;

import jakarta.validation.constraints.Min;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.mail.MailSendException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.sql.SQLException;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = GlobalExceptionHandlerTest.TestController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, GlobalExceptionHandlerTest.TestConfig.class,
        GlobalExceptionHandlerTest.TestController.class})
class GlobalExceptionHandlerTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void dataIntegrityIsGenericConflictWithoutSqlOrStackTrace() throws Exception {
        mockMvc.perform(get("/errors/data-integrity"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Порушено обмеження цілісності даних"))
                .andExpect(jsonPath("$.timestamp").value("2026-01-02T03:04:05"))
                .andExpect(safeBody());
    }

    @Test
    void exclusionViolationBecomesReservationConflict() throws Exception {
        mockMvc.perform(get("/errors/exclusion"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Room is already reserved for the selected dates"))
                .andExpect(safeBody());
    }

    @Test
    void optimisticLockIsConflict() throws Exception {
        mockMvc.perform(get("/errors/optimistic"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Дані було змінено паралельно, повторіть операцію"))
                .andExpect(safeBody());
    }

    @Test
    void pessimisticLockReturnsRetryAfter() throws Exception {
        mockMvc.perform(get("/errors/pessimistic"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "1"))
                .andExpect(safeBody());
    }

    @Test
    void cannotAcquireLockReturnsRetryAfter() throws Exception {
        mockMvc.perform(get("/errors/cannot-acquire"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "1"))
                .andExpect(safeBody());
    }

    @Test
    void unknownUrlIsNotFoundWithoutStackTrace() throws Exception {
        mockMvc.perform(get("/there-is-no-such-resource"))
                .andExpect(status().isNotFound())
                .andExpect(safeBody());
    }

    @Test
    void methodValidationReturnsParameterMessage() throws Exception {
        mockMvc.perform(get("/errors/validate").param("count", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("count")))
                .andExpect(safeBody());
    }

    @Test
    void mailFailureIsGenericBadGateway() throws Exception {
        mockMvc.perform(get("/errors/mail"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value("Не вдалося доставити електронний лист"))
                .andExpect(safeBody());
    }

    @Test
    void emailRateLimitReturns429() throws Exception {
        mockMvc.perform(get("/errors/rate-limit"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value("Email limit reached"))
                .andExpect(safeBody());
    }

    @Test
    void missingMailConfigurationReturns503() throws Exception {
        mockMvc.perform(get("/errors/mail-not-configured"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("Email is not configured"))
                .andExpect(safeBody());
    }

    @Test
    void accessDeniedRemainsForbidden() throws Exception {
        mockMvc.perform(get("/errors/denied"))
                .andExpect(status().isForbidden())
                .andExpect(safeBody());
    }

    private org.springframework.test.web.servlet.ResultMatcher safeBody() {
        return result -> {
            String body = result.getResponse().getContentAsString();
            org.junit.jupiter.api.Assertions.assertFalse(body.contains("trace"), body);
            org.junit.jupiter.api.Assertions.assertFalse(body.contains("SELECT"), body);
            org.junit.jupiter.api.Assertions.assertFalse(body.contains("secret SQL"), body);
        };
    }

    @RestController
    static class TestController {
        @GetMapping("/errors/data-integrity")
        void dataIntegrity() { throw new DataIntegrityViolationException("secret SQL constraint text"); }

        @GetMapping("/errors/exclusion")
        void exclusion() {
            throw new DataIntegrityViolationException("secret SQL", new SQLException("secret SQL", "23P01"));
        }

        @GetMapping("/errors/optimistic")
        void optimistic() { throw new OptimisticLockingFailureException("private detail"); }

        @GetMapping("/errors/pessimistic")
        void pessimistic() { throw new PessimisticLockingFailureException("private detail"); }

        @GetMapping("/errors/cannot-acquire")
        void cannotAcquire() { throw new CannotAcquireLockException("private detail"); }

        @GetMapping("/errors/validate")
        void validate(@RequestParam @Min(2) int count) {}

        @GetMapping("/errors/mail")
        void mail() { throw new MailSendException("private detail"); }

        @GetMapping("/errors/rate-limit")
        void rateLimit() { throw new TooManyRequestsException("Email limit reached"); }

        @GetMapping("/errors/mail-not-configured")
        void mailNotConfigured() { throw new ServiceUnavailableException("Email is not configured"); }

        @GetMapping("/errors/denied")
        void denied() { throw new AccessDeniedException("private detail"); }
    }

    @Configuration(proxyBeanMethods = false)
    static class TestConfig {
        @Bean
        Clock clock() { return Clock.fixed(Instant.parse("2026-01-02T03:04:05Z"), ZoneOffset.UTC); }
    }
}
