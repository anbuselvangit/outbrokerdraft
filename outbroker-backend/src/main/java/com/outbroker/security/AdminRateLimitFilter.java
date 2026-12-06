package com.outbroker.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.outbroker.common.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sliding-window rate limiter protecting Admin authentication endpoints against brute-force attacks.
 * Uses request.getRemoteAddr() (resolved safely via Spring trusted-proxy forward-headers strategy,
 * never trusting raw client-supplied X-Forwarded-For headers).
 */
@Component
public class AdminRateLimitFilter extends OncePerRequestFilter {

    private final int maxAttempts;
    private final long windowSeconds;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, Deque<Instant>> attemptsByIp = new ConcurrentHashMap<>();

    public AdminRateLimitFilter(
            @Value("${outbroker.admin.rate-limit.max-attempts:10}") int maxAttempts,
            @Value("${outbroker.admin.rate-limit.window-seconds:900}") long windowSeconds,
            ObjectMapper objectMapper
    ) {
        this.maxAttempts = Math.max(3, maxAttempts);
        this.windowSeconds = Math.max(60, windowSeconds);
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String uri = request.getRequestURI();
        return !"/api/v1/admin/auth/login".equals(uri)
                && !"/api/v1/admin/auth/setup".equals(uri)
                && !"/api/v1/admin/auth/change-password".equals(uri);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String key = (request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr()) + ":" + request.getRequestURI();
        Instant now = Instant.now();
        Instant cutoff = now.minusSeconds(windowSeconds);

        Deque<Instant> timestamps = attemptsByIp.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxAttempts) {
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setHeader("Retry-After", String.valueOf(windowSeconds));
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                objectMapper.writeValue(
                        response.getWriter(),
                        ApiResponse.error("Too many authentication attempts. Please wait before trying again.")
                );
                return;
            }
            timestamps.addLast(now);
        }

        filterChain.doFilter(request, response);
    }
}
