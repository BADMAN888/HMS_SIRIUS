package com.sirius.sirius.security;

import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.repository.UserRepository;
import com.sirius.sirius.store.enums.Role;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtFilterUserStateTest {
    private static final Instant ISSUED_AT = Instant.parse("2026-03-01T10:00:00Z");

    @Test
    void rejectsDisabledUsersWithUnauthorized() throws Exception {
        UserEntity user = new UserEntity();
        user.setEmail("user@example.test");
        user.setRole(Role.RECEPTIONIST);
        user.setEnabled(false);

        assertEquals(401, invokeFilter(user));
    }

    @Test
    void rejectsAccessTokenIssuedBeforePasswordChange() throws Exception {
        UserEntity user = new UserEntity();
        user.setEmail("user@example.test");
        user.setRole(Role.RECEPTIONIST);
        user.setPasswordChangedAt(ISSUED_AT.plusSeconds(1));

        assertEquals(401, invokeFilter(user));
    }

    @Test
    void acceptsAccessTokenIssuedAtPasswordChangeSecond() throws Exception {
        UserEntity user = new UserEntity();
        user.setEmail("user@example.test");
        user.setRole(Role.RECEPTIONIST);
        user.setPasswordChangedAt(ISSUED_AT);

        assertEquals(200, invokeFilter(user));
    }

    @Test
    void authenticatesUserWithExplicitPermissions() throws Exception {
        UserEntity user = new UserEntity();
        user.setEmail("user@example.test");
        user.setRole(Role.RECEPTIONIST);
        user.setPermissions(java.util.EnumSet.of(com.sirius.sirius.store.enums.Permission.RESERVATIONS_VIEW));

        assertEquals(200, invokeFilter(user));
    }

    @Test
    void authenticatesUserWithNoPermissionsUsingRoleDefaults() throws Exception {
        UserEntity user = new UserEntity();
        user.setEmail("user@example.test");
        user.setRole(Role.RECEPTIONIST);
        user.setPermissions(java.util.EnumSet.noneOf(com.sirius.sirius.store.enums.Permission.class));

        assertEquals(200, invokeFilter(user));
    }

    private int invokeFilter(UserEntity user) throws Exception {
        String secret = Base64.getEncoder().encodeToString(new byte[32]);
        JwtService jwtService = new JwtService(secret, Duration.ofMinutes(15),
                Clock.fixed(ISSUED_AT, ZoneOffset.UTC));
        UserRepository users = mock(UserRepository.class);
        when(users.findWithHotelAndPermissionsByEmailIgnoreCase("user@example.test")).thenReturn(Optional.of(user));
        JwtFilter filter = new JwtFilter(jwtService, users,
                new SecurityErrorResponseWriter(new ObjectMapper()));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setServletPath("/api/me");
        request.addHeader("Authorization", "Bearer " + jwtService.generateToken(user.getEmail()));
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> ((HttpServletResponse) res).setStatus(200));
        return response.getStatus();
    }
}
