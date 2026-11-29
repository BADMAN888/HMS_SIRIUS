package com.sirius.sirius.service.auth;

import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.repository.RefreshTokenRepository;
import com.sirius.sirius.store.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserCredentialServiceTest {
    private static final Instant NOW = Instant.parse("2026-04-01T10:15:30.987Z");

    @Test
    void resetPasswordUpdatesTimestampAndRevokesAllRefreshTokens() {
        UserRepository users = mock(UserRepository.class);
        RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        UserEntity user = user();
        when(users.findByIdForUpdate(5L)).thenReturn(Optional.of(user));
        when(encoder.encode("new-strong-password")).thenReturn("encoded-password");
        UserCredentialService service = service(users, refreshTokens, encoder);

        service.resetPassword(5L, "new-strong-password");

        assertEquals("encoded-password", user.getPassword());
        assertEquals(Instant.parse("2026-04-01T10:15:30Z"), user.getPasswordChangedAt());
        verify(refreshTokens).revokeAllActiveByUserId(5L);
    }

    @Test
    void ownPasswordChangeRequiresCurrentPasswordAndRevokesSessions() {
        UserRepository users = mock(UserRepository.class);
        RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        UserEntity user = user();
        when(users.findByIdForUpdate(5L)).thenReturn(Optional.of(user));
        when(encoder.matches("wrong", "old-hash")).thenReturn(false);
        when(encoder.matches("current", "old-hash")).thenReturn(true);
        when(encoder.encode("new-strong-password")).thenReturn("new-hash");
        UserCredentialService service = service(users, refreshTokens, encoder);

        assertThrows(ValidationException.class,
                () -> service.changeOwnPassword(5L, "wrong", "new-strong-password"));
        verify(refreshTokens, never()).revokeAllActiveByUserId(any());

        service.changeOwnPassword(5L, "current", "new-strong-password");
        assertEquals("new-hash", user.getPassword());
        verify(refreshTokens).revokeAllActiveByUserId(5L);
    }

    private UserCredentialService service(UserRepository users, RefreshTokenRepository refreshTokens,
                                          PasswordEncoder encoder) {
        return new UserCredentialService(users, refreshTokens, encoder, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private UserEntity user() {
        UserEntity user = new UserEntity();
        user.setId(5L);
        user.setPassword("old-hash");
        return user;
    }
}
