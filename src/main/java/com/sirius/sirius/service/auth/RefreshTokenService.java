package com.sirius.sirius.service.auth;

import com.sirius.sirius.exception.UnauthorizedException;
import com.sirius.sirius.store.entity.RefreshTokenEntity;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final long REFRESH_TOKEN_DAYS = 30;
    private static final long EXPIRED_TOKEN_RETENTION_DAYS = 7;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;
    private final Clock clock;

    @Transactional
    public String create(UserEntity user) {
        String rawToken = generateToken();
        RefreshTokenEntity refreshToken = new RefreshTokenEntity();
        refreshToken.setTokenHash(hashToken(rawToken));
        refreshToken.setUser(user);
        refreshToken.setExpiresAt(clock.instant().plus(REFRESH_TOKEN_DAYS, ChronoUnit.DAYS));
        refreshToken.setRevoked(false);
        refreshTokenRepository.save(refreshToken);
        return rawToken;
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public Rotation rotate(String rawToken) {
        RefreshTokenEntity current = refreshTokenRepository
                .findByTokenHashForUpdate(hashToken(rawToken))
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        if (current.isRevoked()) {
            refreshTokenRepository.revokeAllActiveByUserId(current.getUser().getId());
            throw new UnauthorizedException("Invalid refresh token");
        }
        if (!current.getUser().isEnabled()) {
            throw new UnauthorizedException("Invalid refresh token");
        }
        if (!current.getExpiresAt().isAfter(clock.instant())) {
            throw new UnauthorizedException("Refresh token is expired or revoked");
        }

        current.setRevoked(true);
        refreshTokenRepository.save(current);
        String nextToken = create(current.getUser());
        return new Rotation(nextToken, current.getUser());
    }

    @Transactional
    public void logout(String rawToken) {
        refreshTokenRepository.findByTokenHashForUpdate(hashToken(rawToken))
                .filter(token -> !token.isRevoked())
                .ifPresent(token -> {
                    token.setRevoked(true);
                    refreshTokenRepository.save(token);
                });
    }

    @Transactional
    public void logoutAll(UserEntity user) {
        if (user == null || user.getId() == null) {
            throw new UnauthorizedException("Authentication required");
        }
        refreshTokenRepository.revokeAllActiveByUserId(user.getId());
    }

    @Scheduled(fixedDelayString = "${app.auth.refresh-token-cleanup-interval:1h}")
    @Transactional
    public void cleanupExpiredTokens() {
        refreshTokenRepository.deleteExpiredBefore(
                clock.instant().minus(EXPIRED_TOKEN_RETENTION_DAYS, ChronoUnit.DAYS));
    }

    static String hashToken(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public record Rotation(String token, UserEntity user) {
    }
}
