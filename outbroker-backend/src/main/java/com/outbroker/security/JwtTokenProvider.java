package com.outbroker.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Date;
import java.util.UUID;

/**
 * Generates and verifies HMAC-SHA256 JWT access and refresh tokens.
 * Fails fast in production if JWT_SECRET is missing or shorter than 32 characters.
 */
@Component
public class JwtTokenProvider {

    public static final String AUDIENCE_CUSTOMER = "CUSTOMER_APP";
    public static final String AUDIENCE_ADMIN = "ADMIN_WEB";

    private final SecretKey signingKey;
    private final long accessExpirationMs;
    private final long refreshExpirationMs;

    public JwtTokenProvider(
            @Value("${outbroker.jwt.secret:}") String configuredSecret,
            @Value("${outbroker.jwt.access-expiration-ms:900000}") long accessExpirationMs,
            @Value("${outbroker.jwt.refresh-expiration-ms:2592000000}") long refreshExpirationMs,
            Environment environment
    ) {
        this.accessExpirationMs = accessExpirationMs;
        this.refreshExpirationMs = refreshExpirationMs;

        boolean isProd = environment != null && Arrays.stream(environment.getActiveProfiles())
                .anyMatch(p -> "prod".equalsIgnoreCase(p) || "production".equalsIgnoreCase(p));

        byte[] keyBytes;
        if (configuredSecret != null && configuredSecret.trim().length() >= 32) {
            keyBytes = configuredSecret.trim().getBytes(StandardCharsets.UTF_8);
        } else if (isProd) {
            throw new IllegalStateException(
                    "JWT_SECRET environment variable must be configured with at least 32 characters in production."
            );
        } else {
            keyBytes = new byte[32];
            new SecureRandom().nextBytes(keyBytes);
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateAccessToken(Long userId, String email, String role, String audience) {
        return generateAccessToken(userId, email, role, audience, UUID.randomUUID().toString());
    }

    public String generateAccessToken(Long userId, String email, String role, String audience, String sessionJti) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + accessExpirationMs);
        return Jwts.builder()
                .id(sessionJti)
                .subject(String.valueOf(userId))
                .claim("email", email)
                .claim("role", role)
                .claim("type", "ACCESS")
                .claim("aud", audience)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(signingKey)
                .compact();
    }

    public String generateRefreshToken(Long userId, String audience) {
        return generateRefreshToken(userId, audience, UUID.randomUUID().toString());
    }

    public String generateRefreshToken(Long userId, String audience, String sessionJti) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + refreshExpirationMs);
        return Jwts.builder()
                .id(sessionJti)
                .subject(String.valueOf(userId))
                .claim("type", "REFRESH")
                .claim("aud", audience)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(signingKey)
                .compact();
    }

    public Claims parseAndValidate(String token) throws JwtException {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public long getRefreshExpirationMs() {
        return refreshExpirationMs;
    }

    public String hmacSha256Hex(String input) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(signingKey);
            byte[] digest = mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }

    public static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
