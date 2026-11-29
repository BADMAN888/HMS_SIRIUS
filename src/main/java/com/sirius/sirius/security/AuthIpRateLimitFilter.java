package com.sirius.sirius.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

public class AuthIpRateLimitFilter extends OncePerRequestFilter {
    private final SecurityErrorResponseWriter errorResponseWriter;
    private final Clock clock;
    private final int maxRequests;
    private final Duration window;
    private final ConcurrentHashMap<String, Deque<Instant>> requestsByIp = new ConcurrentHashMap<>();
    private final RequestMatcher authPath = request -> {
        String path = request.getServletPath();
        if (path == null || path.isBlank()) path = request.getRequestURI();
        return path.equals("/auth") || path.startsWith("/auth/");
    };

    public AuthIpRateLimitFilter(SecurityErrorResponseWriter errorResponseWriter, Clock clock,
                                 int maxRequests, Duration window) {
        if (maxRequests < 1 || window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("Auth IP rate limit must have a positive request count and window");
        }
        this.errorResponseWriter = errorResponseWriter;
        this.clock = clock;
        this.maxRequests = maxRequests;
        this.window = window;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !authPath.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String ip = request.getRemoteAddr();
        Instant now = clock.instant();
        Deque<Instant> requests = requestsByIp.computeIfAbsent(ip, ignored -> new ArrayDeque<>());
        synchronized (requests) {
            Instant cutoff = now.minus(window);
            while (!requests.isEmpty() && !requests.peekFirst().isAfter(cutoff)) {
                requests.removeFirst();
            }
            if (requests.size() >= maxRequests) {
                errorResponseWriter.write(request, response, HttpStatus.TOO_MANY_REQUESTS, "Too many requests");
                return;
            }
            requests.addLast(now);
        }
        chain.doFilter(request, response);
    }
}
