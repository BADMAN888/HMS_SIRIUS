package com.sirius.sirius.service.auth;

import com.sirius.sirius.dto.auth.AuthRequest;
import com.sirius.sirius.exception.UnauthorizedException;
import com.sirius.sirius.security.JwtService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AuthServiceLoginProtectionTest {
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void locksAfterConfiguredFailuresAndUnlocksAtDurationUsingClock() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtService jwt = mock(JwtService.class);
        RefreshTokenService refreshTokens = mock(RefreshTokenService.class);
        MutableClock clock = new MutableClock(NOW);
        UserEntity user = new UserEntity();
        user.setId(4L);
        user.setEmail("guest@example.test");
        user.setPassword("bcrypt-hash");
        when(users.findByEmailIgnoreCaseForUpdate("guest@example.test")).thenReturn(Optional.of(user));
        when(encoder.matches(any(CharSequence.class), eq("bcrypt-hash"))).thenReturn(false, false, false, false, false, true);
        when(users.save(any(UserEntity.class))).thenAnswer(call -> call.getArgument(0));
        when(jwt.generateToken(user.getEmail())).thenReturn("access-token");
        when(refreshTokens.create(user)).thenReturn("refresh-token");
        AuthService service = service(users, encoder, jwt, refreshTokens, clock);

        for (int attempt = 0; attempt < 5; attempt++) {
            UnauthorizedException error = assertThrows(UnauthorizedException.class,
                    () -> service.login(new AuthRequest(user.getEmail(), "wrong-password")));
            assertEquals("Invalid credentials", error.getMessage());
        }
        assertEquals(5, user.getFailedLoginAttempts());
        assertEquals(NOW.plus(Duration.ofMinutes(15)), user.getLockedUntil());

        UnauthorizedException lockedError = assertThrows(UnauthorizedException.class,
                () -> service.login(new AuthRequest(user.getEmail(), "correct-password")));
        assertEquals("Invalid credentials", lockedError.getMessage());
        assertEquals(5, user.getFailedLoginAttempts());

        clock.advance(Duration.ofMinutes(15));
        var response = service.login(new AuthRequest(user.getEmail(), "correct-password"));
        assertEquals("access-token", response.token());
        assertEquals(0, user.getFailedLoginAttempts());
        assertNull(user.getLockedUntil());
    }

    @Test
    void unknownAndWrongPasswordUsersGetTheSameErrorAndUnknownUserRunsDummyHash() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        UserEntity user = new UserEntity();
        user.setEmail("known@example.test");
        user.setPassword("known-hash");
        when(users.findByEmailIgnoreCaseForUpdate("unknown@example.test")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCaseForUpdate("known@example.test")).thenReturn(Optional.of(user));
        when(encoder.matches(any(CharSequence.class), anyString())).thenReturn(false);
        AuthService service = service(users, encoder, mock(JwtService.class), mock(RefreshTokenService.class),
                new MutableClock(NOW));

        UnauthorizedException unknown = assertThrows(UnauthorizedException.class,
                () -> service.login(new AuthRequest("unknown@example.test", "bad")));
        UnauthorizedException wrongPassword = assertThrows(UnauthorizedException.class,
                () -> service.login(new AuthRequest("known@example.test", "bad")));

        assertEquals(wrongPassword.getMessage(), unknown.getMessage());
        verify(encoder).matches(eq("bad"), argThat(hash -> hash.startsWith("$2a$10$")));
    }

    @Test
    void disabledAccountCannotLoginOrRefresh() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtService jwt = mock(JwtService.class);
        RefreshTokenService refreshTokens = mock(RefreshTokenService.class);
        UserEntity disabled = new UserEntity();
        disabled.setEmail("disabled@example.test");
        disabled.setPassword("stored-hash");
        disabled.setEnabled(false);
        when(users.findByEmailIgnoreCaseForUpdate("disabled@example.test")).thenReturn(Optional.of(disabled));
        when(encoder.matches("password", "stored-hash")).thenReturn(true);
        when(refreshTokens.rotate("refresh-token"))
                .thenReturn(new RefreshTokenService.Rotation("next-token", disabled));
        AuthService service = service(users, encoder, jwt, refreshTokens, new MutableClock(NOW));

        UnauthorizedException loginError = assertThrows(UnauthorizedException.class,
                () -> service.login(new AuthRequest(disabled.getEmail(), "password")));
        UnauthorizedException refreshError = assertThrows(UnauthorizedException.class,
                () -> service.refresh("refresh-token"));

        assertEquals("Invalid credentials", loginError.getMessage());
        assertEquals("Invalid refresh token", refreshError.getMessage());
        verify(jwt, never()).generateToken(anyString());
    }

    private AuthService service(UserRepository users, PasswordEncoder encoder, JwtService jwt,
                                RefreshTokenService refreshTokens, Clock clock) {
        AuthService service = new AuthService(users, encoder, jwt, refreshTokens, clock);
        ReflectionTestUtils.setField(service, "maxFailedAttempts", 5);
        ReflectionTestUtils.setField(service, "lockoutDuration", Duration.ofMinutes(15));
        return service;
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instant; }
    }
}
