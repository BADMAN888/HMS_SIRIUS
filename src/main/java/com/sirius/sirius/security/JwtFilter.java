package com.sirius.sirius.security;

import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.enums.Permission;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.repository.UserRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class JwtFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final SecurityErrorResponseWriter errorResponseWriter;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();

        return path.equals("/auth")
                || path.equals("/auth/login")
                || path.equals("/auth/register")
                || path.equals("/auth/refresh")
                || path.equals("/auth/logout");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);

        try {
            String email = jwtService.extractEmail(token);
            Instant issuedAt = jwtService.extractIssuedAt(token);

            UserEntity user = userRepository.findWithHotelAndPermissionsByEmailIgnoreCase(email)
                    .orElse(null);

            if (user == null || !user.isEnabled()
                    || (user.getPasswordChangedAt() != null
                    && (issuedAt == null || issuedAt.isBefore(user.getPasswordChangedAt())))) {
                SecurityContextHolder.clearContext();

                errorResponseWriter.write(
                        request,
                        response,
                        HttpStatus.UNAUTHORIZED,
                        "Invalid access token"
                );

                return;
            }

            List<GrantedAuthority> authorities = new ArrayList<>();
            authorities.add(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
            Set<Permission> permissions = user.getRole() == Role.ADMIN
                    ? EnumSet.allOf(Permission.class)
                    : (user.getPermissions() != null && !user.getPermissions().isEmpty()
                        ? user.getPermissions()
                        : Permission.defaultForRole(user.getRole()));
            for (Permission permission : permissions) {
                authorities.add(new SimpleGrantedAuthority("PERM_" + permission.name()));
            }

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            user,
                            null,
                            authorities
                    );

            SecurityContextHolder.getContext()
                    .setAuthentication(authentication);

            filterChain.doFilter(request, response);

        } catch (JwtException | IllegalArgumentException ex) {
            SecurityContextHolder.clearContext();

            errorResponseWriter.write(
                    request,
                    response,
                    HttpStatus.UNAUTHORIZED,
                    "Invalid or expired access token"
            );
        }
    }
}
