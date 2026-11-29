package com.sirius.sirius.service.auth;

import com.sirius.sirius.exception.UnauthorizedException;
import com.sirius.sirius.store.entity.RefreshTokenEntity;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.repository.RefreshTokenRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class RefreshTokenServiceTest {
    private static final Instant NOW = Instant.parse("2026-02-01T12:00:00Z");

    @Test
    void creationReturnsRandomUrlSafeTokenAndPersistsOnlyItsSha256Hash() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        when(repository.save(any(RefreshTokenEntity.class))).thenAnswer(call -> call.getArgument(0));
        RefreshTokenService service = new RefreshTokenService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

        String rawToken = service.create(new UserEntity());

        assertTrue(Pattern.matches("[A-Za-z0-9_-]{43}", rawToken));
        verify(repository).save(argThat(saved -> saved.getTokenHash().length() == 64
                && !saved.getTokenHash().equals(rawToken)
                && saved.getExpiresAt().equals(NOW.plusSeconds(30L * 24 * 60 * 60))));
    }

    @Test
    void rotationLocksAndRevokesThePresentedTokenBeforeIssuingAnother() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        RefreshTokenService service = new RefreshTokenService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        UserEntity user = new UserEntity();
        user.setId(9L);
        RefreshTokenEntity oldToken = activeToken(user);
        when(repository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(oldToken));
        when(repository.save(any(RefreshTokenEntity.class))).thenAnswer(call -> call.getArgument(0));

        RefreshTokenService.Rotation rotated = service.rotate("old-token");

        assertTrue(oldToken.isRevoked());
        assertTrue(Pattern.matches("[A-Za-z0-9_-]{43}", rotated.token()));
        assertSame(user, rotated.user());
        verify(repository).findByTokenHashForUpdate(RefreshTokenService.hashToken("old-token"));
        verify(repository, times(2)).save(any(RefreshTokenEntity.class));
    }

    @Test
    void reuseOfRevokedTokenRevokesAllOtherActiveTokensAndReturnsUnauthorized() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        RefreshTokenService service = new RefreshTokenService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        UserEntity user = new UserEntity();
        user.setId(9L);
        RefreshTokenEntity reused = activeToken(user);
        reused.setRevoked(true);
        when(repository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(reused));

        UnauthorizedException error = assertThrows(UnauthorizedException.class,
                () -> service.rotate("reused-token"));

        assertEquals("Invalid refresh token", error.getMessage());
        verify(repository).revokeAllActiveByUserId(9L);
        verify(repository, never()).save(any(RefreshTokenEntity.class));
    }

    @Test
    void disabledUserCannotRotateRefreshToken() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        RefreshTokenService service = new RefreshTokenService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        UserEntity user = new UserEntity();
        user.setId(9L);
        user.setEnabled(false);
        RefreshTokenEntity token = activeToken(user);
        when(repository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(token));

        assertThrows(UnauthorizedException.class, () -> service.rotate("old-token"));

        verify(repository, never()).revokeAllActiveByUserId(any());
        verify(repository, never()).save(any(RefreshTokenEntity.class));
    }

    @Test
    void logoutRevokesSingleTokenAndLogoutAllRevokesActiveTokensForUser() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        RefreshTokenService service = new RefreshTokenService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        UserEntity user = new UserEntity();
        user.setId(11L);
        RefreshTokenEntity token = activeToken(user);
        when(repository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(token));
        when(repository.save(any(RefreshTokenEntity.class))).thenAnswer(call -> call.getArgument(0));

        service.logout("logout-token");
        service.logoutAll(user);

        assertTrue(token.isRevoked());
        verify(repository).revokeAllActiveByUserId(11L);
        verify(repository).save(token);
    }

    @Test
    void cleanupDeletesOnlyTokensExpiredMoreThanSevenDaysAgo() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        RefreshTokenService service = new RefreshTokenService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

        service.cleanupExpiredTokens();

        verify(repository).deleteExpiredBefore(NOW.minusSeconds(7L * 24 * 60 * 60));
    }

    private RefreshTokenEntity activeToken(UserEntity user) {
        RefreshTokenEntity token = new RefreshTokenEntity();
        token.setTokenHash(RefreshTokenService.hashToken("old-token"));
        token.setUser(user);
        token.setExpiresAt(NOW.plusSeconds(600));
        token.setRevoked(false);
        return token;
    }
}
