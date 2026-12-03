package com.outbroker.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Date;

/**
 * Generates and verifies HMAC-SHA256 JWT access and refresh tokens.
 * Reads JWT_SECRET from environment; uses an ephemeral 256-bit SecureRandom key if unset in local dev.
 */
@Component
public class JwtTokenProvider {

    private final SecretKey signingKey;
    private final long accessExpirationMs;
    private final long refreshExpirationMs;

    public JwtTokenProvider(
            @Value("${outbroker.jwt.secret:}") String configuredSecret,
            @Value("${outbroker.jwt.access-expiration-ms:3600000}") long accessExpirationMs,
            @Value("${outbroker.jwt.refresh-expiration-ms:2592000000}") long refreshExpirationMs
    ) {
        this.accessExpirationMs = accessExpirationMs;
        this.refreshExpirationMs = refreshExpirationMs;
        byte[] keyBytes;
        if (configuredSecret != null && configuredSecret.trim().length() >= 32) {
            keyBytes = configuredSecret.trim().getBytes(StandardCharsets.UTF_8);
        } else {
            keyBytes = new byte[32];
            new SecureRandom().nextBytes(keyBytes);
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public static final String AUDIENCE_CUSTOMER = "CUSTOMER_APP";
    public static final String AUDIENCE_ADMIN = "ADMIN_WEB";

    public String generateAccessToken(Long userId, String email, String role, String audience) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + accessExpirationMs);
        return Jwts.builder()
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
        Date now = new Date();
        Date expiry = new Date(now.getTime() + refreshExpirationMs);
        return Jwts.builder()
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
