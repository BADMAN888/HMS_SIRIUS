package com.sirius.sirius.security;

import com.sirius.sirius.store.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Duration;
import java.util.Base64;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(properties = {"app.swagger.enabled=false", "app.auth.rate-limit.max-requests=2"})
@Import({SecurityConfig.class, CorsConfig.class, AuthIpRateLimitConfig.class, SwaggerSecurityTest.TestBeans.class})
class SwaggerSecurityTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void swaggerUiRequiresAuthenticationWhenDisabled() throws Exception {
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authFloodIsLimitedByClientIp() throws Exception {
        mockMvc.perform(get("/auth/no-such-endpoint"));
        mockMvc.perform(get("/auth/no-such-endpoint"));
        mockMvc.perform(get("/auth/no-such-endpoint"))
                .andExpect(status().isTooManyRequests());
    }

    @Configuration(proxyBeanMethods = false)
    static class TestBeans {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }

        @Bean
        JwtFilter jwtFilter(SecurityErrorResponseWriter errorResponseWriter) {
            String secret = Base64.getEncoder().encodeToString(new byte[32]);
            JwtService jwtService = new JwtService(secret, Duration.ofMinutes(15), Clock.systemUTC());
            return new JwtFilter(jwtService, mock(UserRepository.class), errorResponseWriter);
        }

        @Bean
        SecurityErrorResponseWriter securityErrorResponseWriter(ObjectMapper objectMapper) {
            return new SecurityErrorResponseWriter(objectMapper);
        }
    }
}
