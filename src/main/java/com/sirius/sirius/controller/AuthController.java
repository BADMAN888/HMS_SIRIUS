package com.sirius.sirius.controller;

import com.sirius.sirius.dto.auth.AuthRequest;
import com.sirius.sirius.dto.auth.RegisterRequest;
import com.sirius.sirius.dto.auth.AuthResponse;
import com.sirius.sirius.service.auth.AuthService;
import com.sirius.sirius.service.auth.RefreshTokenService;
import com.sirius.sirius.store.entity.UserEntity;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.RequestHeader;
import java.time.Duration;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;

    @Value("${app.auth.refresh-cookie-secure:true}")
    private boolean refreshCookieSecure;
    @Value("${app.auth.refresh-cookie-same-site:Strict}")
    private String refreshCookieSameSite;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request
    ) {
        return authResponse(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody AuthRequest request
    ) {
        return authResponse(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @CookieValue(name = "sirius_refresh", required = false) String refreshToken,
            @RequestHeader(name = "X-Refresh-Request") String refreshRequest
    ) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new com.sirius.sirius.exception.UnauthorizedException("Invalid refresh token");
        }
        return authResponse(authService.refresh(refreshToken));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = "sirius_refresh", required = false) String refreshToken,
            @RequestHeader(name = "X-Refresh-Request") String refreshRequest
    ) {
        if (refreshToken != null && !refreshToken.isBlank()) refreshTokenService.logout(refreshToken);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, clearRefreshCookie().toString()).build();
    }

    private ResponseEntity<AuthResponse> authResponse(AuthResponse response) {
        ResponseCookie cookie = ResponseCookie.from("sirius_refresh", response.refreshToken())
                .httpOnly(true).secure(refreshCookieSecure).sameSite(refreshCookieSameSite)
                .path("/auth").maxAge(Duration.ofDays(30)).build();
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(new AuthResponse(response.token(), null));
    }

    private ResponseCookie clearRefreshCookie() {
        return ResponseCookie.from("sirius_refresh", "").httpOnly(true).secure(refreshCookieSecure)
                .sameSite(refreshCookieSameSite).path("/auth").maxAge(Duration.ZERO).build();
    }

    @PostMapping("/logout-all")
    public ResponseEntity<Void> logoutAll(@AuthenticationPrincipal UserEntity user) {
        refreshTokenService.logoutAll(user);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, clearRefreshCookie().toString()).build();
    }
}
