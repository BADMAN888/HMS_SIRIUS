package com.sirius.sirius.service.auth;

import com.sirius.sirius.dto.auth.AuthRequest;
import com.sirius.sirius.dto.auth.RegisterRequest;
import com.sirius.sirius.dto.auth.AuthResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.UnauthorizedException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.security.JwtService;
import com.sirius.sirius.store.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final Clock clock;

    private static final String DUMMY_PASSWORD_HASH = "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";

    @Value("${app.auth.max-failed-attempts:5}")
    private int maxFailedAttempts;

    @Value("${app.auth.lockout-duration:15m}")
    private Duration lockoutDuration;

    @Value("${app.auth.self-registration-enabled:false}")
    private boolean selfRegistrationEnabled;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (!selfRegistrationEnabled) {
            throw new ForbiddenException("Самостійну реєстрацію вимкнено; обліковий запис створює адміністратор готелю");
        }
        String email = normalizeEmail(request.email());
        if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw new ConflictException(
                    "User with this email already exists"
            );
        }

        UserEntity user = new UserEntity();

        user.setFullName(email);
        user.setEmail(email);
        user.setPassword(
                passwordEncoder.encode(request.password())
        );
        user.setRole(Role.RECEPTIONIST);

        userRepository.save(user);

        return createAuthResponse(user);
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResponse login(AuthRequest request) {
        String password = request.password() == null ? "" : request.password();
        UserEntity user = userRepository.findByEmailIgnoreCaseForUpdate(normalizeEmail(request.email()))
                .orElse(null);

        if (user == null) {
            passwordEncoder.matches(password, DUMMY_PASSWORD_HASH);
            throw invalidCredentials();
        }

        Instant now = clock.instant();
        boolean matches = passwordEncoder.matches(password, user.getPassword());
        if (!user.isEnabled()) {
            throw invalidCredentials();
        }
        if (user.getLockedUntil() != null && now.isBefore(user.getLockedUntil())) {
            throw invalidCredentials();
        }
        if (user.getLockedUntil() != null) {
            user.setLockedUntil(null);
            user.setFailedLoginAttempts(0);
        }
        if (!matches) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= maxFailedAttempts) {
                user.setLockedUntil(now.plus(lockoutDuration));
            }
            userRepository.save(user);
            throw invalidCredentials();
        }

        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(now);
        userRepository.save(user);

        return createAuthResponse(user);
    }

    private UnauthorizedException invalidCredentials() {
        return new UnauthorizedException("Invalid credentials");
    }

    private String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(java.util.Locale.ROOT);
    }

    @Transactional
    public AuthResponse refresh(String refreshToken) {
        RefreshTokenService.Rotation rotated = refreshTokenService.rotate(refreshToken);
        if (!rotated.user().isEnabled()) {
            throw new UnauthorizedException("Invalid refresh token");
        }

        String accessToken =
                jwtService.generateToken(
                        rotated.user().getEmail()
                );

        return new AuthResponse(
                accessToken,
                rotated.token()
        );
    }

    private AuthResponse createAuthResponse(UserEntity user) {
        String accessToken =
                jwtService.generateToken(user.getEmail());

        String refreshToken = refreshTokenService.create(user);

        return new AuthResponse(
                accessToken,
                refreshToken
        );
    }
}
