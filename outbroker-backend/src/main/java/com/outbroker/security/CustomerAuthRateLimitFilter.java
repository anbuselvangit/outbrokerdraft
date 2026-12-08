package com.outbroker.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.outbroker.common.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dual-key sliding-window rate limiter for customer authentication and OTP routes:
 *  - POST /api/v1/auth/login
 *  - POST /api/v1/auth/register
 *  - POST /api/v1/auth/forgot-password
 *  - POST /api/v1/auth/reset-password
 *  - POST /api/v1/auth/email-otp/send
 *  - POST /api/v1/auth/email-otp/verify
 *  - POST /api/v1/auth/phone-otp/send
 *
 * Enforces limits independently by client IP (request.getRemoteAddr()) AND by account identifier
 * (normalized email from request payload or authenticated user ID), returning HTTP 429 with Retry-After.
 * Admin authentication rate limiting remains completely isolated in AdminRateLimitFilter.
 */
@Component
public class CustomerAuthRateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_CACHED_BODY_BYTES = 16 * 1024;

    private final int loginMaxAttempts;
    private final int registerMaxAttempts;
    private final int forgotMaxAttempts;
    private final int otpMaxAttempts;
    private final long windowSeconds;
    private final ObjectMapper objectMapper;

    private final ConcurrentHashMap<String, Deque<Instant>> attemptsByKey = new ConcurrentHashMap<>();

    public CustomerAuthRateLimitFilter(
            @Value("${outbroker.customer-auth.rate-limit.login-max-attempts:10}") int loginMaxAttempts,
            @Value("${outbroker.customer-auth.rate-limit.register-max-attempts:5}") int registerMaxAttempts,
            @Value("${outbroker.customer-auth.rate-limit.forgot-max-attempts:5}") int forgotMaxAttempts,
            @Value("${outbroker.customer-auth.rate-limit.otp-max-attempts:5}") int otpMaxAttempts,
            @Value("${outbroker.customer-auth.rate-limit.window-seconds:900}") long windowSeconds,
            ObjectMapper objectMapper
    ) {
        this.loginMaxAttempts = Math.max(2, loginMaxAttempts);
        this.registerMaxAttempts = Math.max(2, registerMaxAttempts);
        this.forgotMaxAttempts = Math.max(2, forgotMaxAttempts);
        this.otpMaxAttempts = Math.max(2, otpMaxAttempts);
        this.windowSeconds = Math.max(10L, windowSeconds);
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        return resolveRule(request.getRequestURI()) == null;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String uri = request.getRequestURI();
        RateRule rule = resolveRule(uri);
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        HttpServletRequest downstreamRequest = request;
        String accountKey = resolveAuthenticatedAccountKey();

        if (accountKey == null && isJsonBody(request)) {
            CachedBodyRequest wrapped = new CachedBodyRequest(request, MAX_CACHED_BODY_BYTES);
            downstreamRequest = wrapped;
            accountKey = extractEmailFromBody(wrapped.getCachedBody());
        }

        String clientIp = request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr().trim();
        Instant now = Instant.now();

        long ipRetry = checkAndRecord("ip:" + clientIp + ":" + rule.bucket(), rule.maxAttempts(), now);
        if (ipRetry > 0L) {
            writeTooManyRequests(response, ipRetry);
            return;
        }

        if (accountKey != null && !accountKey.isBlank()) {
            long acctRetry = checkAndRecord("acct:" + accountKey + ":" + rule.bucket(), rule.maxAttempts(), now);
            if (acctRetry > 0L) {
                writeTooManyRequests(response, acctRetry);
                return;
            }
        }

        filterChain.doFilter(downstreamRequest, response);
    }

    /** Clears in-memory buckets (useful in unit/integration tests). */
    public void clearBuckets() {
        attemptsByKey.clear();
    }

    private static final int MAX_TRACKED_BUCKETS = 10_000;

    private long checkAndRecord(String key, int maxAttempts, Instant now) {
        Instant cutoff = now.minusSeconds(windowSeconds);
        if (attemptsByKey.size() > MAX_TRACKED_BUCKETS) {
            pruneExpiredBuckets(cutoff);
        }
        Deque<Instant> timestamps = attemptsByKey.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxAttempts) {
                Instant oldest = timestamps.peekFirst();
                long retryAfter = oldest == null
                        ? windowSeconds
                        : Math.max(1L, windowSeconds - (now.getEpochSecond() - oldest.getEpochSecond()));
                return retryAfter;
            }
            timestamps.addLast(now);
            return 0L;
        }
    }

    private void pruneExpiredBuckets(Instant cutoff) {
        attemptsByKey.forEach((bucketKey, deque) -> {
            synchronized (deque) {
                while (!deque.isEmpty() && deque.peekFirst().isBefore(cutoff)) {
                    deque.pollFirst();
                }
                if (deque.isEmpty()) {
                    attemptsByKey.remove(bucketKey, deque);
                }
            }
        });
    }

    private void writeTooManyRequests(HttpServletResponse response, long retryAfterSeconds) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(
                response.getWriter(),
                ApiResponse.error("Too many requests. Please wait " + retryAfterSeconds + " seconds before trying again.")
        );
    }

    private RateRule resolveRule(String uri) {
        if (uri == null) return null;
        return switch (uri) {
            case "/api/v1/auth/login" -> new RateRule("customer_login", loginMaxAttempts);
            case "/api/v1/auth/register" -> new RateRule("customer_register", registerMaxAttempts);
            case "/api/v1/auth/forgot-password" -> new RateRule("customer_forgot_password", forgotMaxAttempts);
            case "/api/v1/auth/reset-password" -> new RateRule("customer_reset_password", forgotMaxAttempts);
            case "/api/v1/auth/email-otp/send", "/api/v1/auth/email-otp/verify", "/api/v1/auth/phone-otp/send" ->
                    new RateRule("customer_otp", otpMaxAttempts);
            default -> null;
        };
    }

    private static String resolveAuthenticatedAccountKey() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof Long userId) {
            return "uid:" + userId;
        }
        return null;
    }

    private static boolean isJsonBody(HttpServletRequest request) {
        String contentType = request.getContentType();
        return contentType != null && contentType.toLowerCase(Locale.ROOT).contains("application/json");
    }

    private String extractEmailFromBody(byte[] body) {
        if (body == null || body.length == 0) return null;
        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode emailNode = root.get("email");
            if (emailNode != null && emailNode.isTextual()) {
                String clean = emailNode.asText().trim().toLowerCase(Locale.ROOT);
                if (!clean.isBlank()) {
                    return "email:" + clean;
                }
            }
        } catch (IOException ignored) {
            // Let Spring MVC handle invalid JSON normally
        }
        return null;
    }

    private record RateRule(String bucket, int maxAttempts) {}

    private static final class CachedBodyRequest extends HttpServletRequestWrapper {
        private final byte[] cachedBody;

        CachedBodyRequest(HttpServletRequest request, int maxBytes) throws IOException {
            super(request);
            this.cachedBody = readBounded(request.getInputStream(), maxBytes);
        }

        byte[] getCachedBody() {
            return cachedBody;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream bais = new ByteArrayInputStream(cachedBody);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return bais.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {}

                @Override
                public int read() {
                    return bais.read();
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }

        private static byte[] readBounded(InputStream in, int maxBytes) throws IOException {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            int total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                int toWrite = Math.min(n, maxBytes - total);
                if (toWrite > 0) {
                    baos.write(buf, 0, toWrite);
                    total += toWrite;
                }
                if (total >= maxBytes) {
                    break;
                }
            }
            return baos.toByteArray();
        }
    }
}
