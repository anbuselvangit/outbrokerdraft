package com.outbroker.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.outbroker.common.ApiResponse;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Independent Cloudflare Access RS256 JWT verification gate applied ONLY to /api/v1/admin/** routes.
 * Preserves public/JWT customer Android APIs (/api/v1/auth/**, /api/v1/properties/**, /api/v1/search/**).
 * When enabled in production, prevents direct-origin bypass on Railway even if the Railway URL is discovered.
 */
@Component
public class CloudflareAccessFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(CloudflareAccessFilter.class);
    private static final String CF_HEADER = "Cf-Access-Jwt-Assertion";
    private static final String CF_COOKIE = "CF_Authorization";
    private static final Duration JWKS_TTL = Duration.ofMinutes(10);

    private final boolean enabled;
    private final String expectedIssuer;
    private final String expectedAudience;
    private final Set<String> allowedAdminEmails;
    private final ObjectMapper objectMapper;
    private final Supplier<Map<String, PublicKey>> jwksSupplier;

    private volatile Map<String, PublicKey> cachedKeys = Collections.emptyMap();
    private volatile Instant lastJwksFetch = Instant.EPOCH;

    @Autowired
    public CloudflareAccessFilter(
            @Value("${outbroker.cloudflare.enabled:false}") boolean enabled,
            @Value("${outbroker.cloudflare.team-domain:}") String teamDomain,
            @Value("${outbroker.cloudflare.audience:}") String expectedAudience,
            @Value("${outbroker.cloudflare.allowed-emails:}") String allowedEmailsCsv,
            @Value("${outbroker.admin.bootstrap-email:}") String bootstrapAdminEmail,
            ObjectMapper objectMapper
    ) {
        this(enabled, teamDomain, expectedAudience, allowedEmailsCsv, bootstrapAdminEmail, objectMapper, null);
    }

    CloudflareAccessFilter(
            boolean enabled,
            String teamDomain,
            String expectedAudience,
            String allowedEmailsCsv,
            String bootstrapAdminEmail,
            ObjectMapper objectMapper,
            Supplier<Map<String, PublicKey>> customJwksSupplier
    ) {
        this.enabled = enabled;
        this.objectMapper = objectMapper;
        String cleanDomain = teamDomain == null ? "" : teamDomain.trim()
                .replaceAll("^https?://", "")
                .replaceAll("/+$", "");
        this.expectedIssuer = cleanDomain.isEmpty() ? "" : "https://" + cleanDomain;
        this.expectedAudience = expectedAudience == null ? "" : expectedAudience.trim();

        Set<String> emails = Arrays.stream((allowedEmailsCsv == null ? "" : allowedEmailsCsv).split(","))
                .map(s -> s.trim().toLowerCase(Locale.ROOT))
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
        if (emails.isEmpty() && bootstrapAdminEmail != null && !bootstrapAdminEmail.isBlank()) {
            emails.add(bootstrapAdminEmail.trim().toLowerCase(Locale.ROOT));
        }
        this.allowedAdminEmails = Collections.unmodifiableSet(emails);

        if (customJwksSupplier != null) {
            this.jwksSupplier = customJwksSupplier;
        } else {
            HttpClient httpClient = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
            this.jwksSupplier = () -> fetchCloudflareJwks(httpClient, this.expectedIssuer, objectMapper);
        }

        if (this.enabled && (this.expectedIssuer.isEmpty() || this.expectedAudience.isEmpty())) {
            throw new IllegalStateException(
                    "CLOUDFLARE_ACCESS_ENABLED=true requires CLOUDFLARE_TEAM_DOMAIN and CLOUDFLARE_ACCESS_AUD."
            );
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled) {
            return true;
        }
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String uri = request.getRequestURI();
        return uri == null || !uri.startsWith("/api/v1/admin/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String assertion = extractAssertion(request);
        if (assertion == null || assertion.isBlank()) {
            writeError(response, HttpStatus.UNAUTHORIZED,
                    "Cloudflare Access verification required for Admin endpoints.");
            return;
        }

        try {
            String kid = extractKeyId(assertion);
            PublicKey signingKey = resolvePublicKey(kid);
            if (signingKey == null) {
                writeError(response, HttpStatus.UNAUTHORIZED,
                        "Unable to verify Cloudflare Access signing key.");
                return;
            }

            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(expectedIssuer)
                    .build()
                    .parseSignedClaims(assertion)
                    .getPayload();

            if (!hasExpectedAudience(claims.get("aud"))) {
                writeError(response, HttpStatus.FORBIDDEN,
                        "Cloudflare Access token audience is not authorized for this Admin API.");
                return;
            }

            String email = claims.get("email", String.class);
            if (email == null || email.isBlank()) {
                writeError(response, HttpStatus.FORBIDDEN,
                        "Cloudflare Access identity email claim is missing.");
                return;
            }
            String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
            if (!allowedAdminEmails.isEmpty() && !allowedAdminEmails.contains(normalizedEmail)) {
                writeError(response, HttpStatus.FORBIDDEN,
                        "Identity is not on the authorized OUTBROKER Administrator allowlist.");
                return;
            }

            request.setAttribute("cf.access.email", normalizedEmail);
            filterChain.doFilter(request, response);
        } catch (JwtException | IllegalArgumentException ex) {
            log.warn("Rejected invalid Cloudflare Access JWT on {}: {}", request.getRequestURI(), ex.getMessage());
            writeError(response, HttpStatus.UNAUTHORIZED,
                    "Invalid or expired Cloudflare Access assertion.");
        }
    }

    private String extractAssertion(HttpServletRequest request) {
        String header = request.getHeader(CF_HEADER);
        if (header != null && !header.isBlank()) {
            return header.trim();
        }
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (CF_COOKIE.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    return cookie.getValue().trim();
                }
            }
        }
        return null;
    }

    private String extractKeyId(String jwt) {
        String[] parts = jwt.split("\\.");
        if (parts.length != 3) {
            throw new IllegalArgumentException("Malformed JWT");
        }
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(parts[0]);
            JsonNode header = objectMapper.readTree(new String(decoded, StandardCharsets.UTF_8));
            String alg = header.path("alg").asText("");
            if (!"RS256".equals(alg)) {
                throw new IllegalArgumentException("Unsupported Cloudflare JWT alg: " + alg);
            }
            String kid = header.path("kid").asText("");
            if (kid.isBlank()) {
                throw new IllegalArgumentException("Missing kid in JWT header");
            }
            return kid;
        } catch (IOException e) {
            throw new IllegalArgumentException("Unable to decode JWT header", e);
        }
    }

    private PublicKey resolvePublicKey(String kid) {
        Instant now = Instant.now();
        boolean stale = Duration.between(lastJwksFetch, now).compareTo(JWKS_TTL) > 0;
        PublicKey key = cachedKeys.get(kid);
        if (key != null && !stale) {
            return key;
        }
        synchronized (this) {
            key = cachedKeys.get(kid);
            if (key != null && Duration.between(lastJwksFetch, Instant.now()).compareTo(JWKS_TTL) <= 0) {
                return key;
            }
            Map<String, PublicKey> refreshed = jwksSupplier.get();
            if (refreshed != null && !refreshed.isEmpty()) {
                cachedKeys = refreshed;
                lastJwksFetch = Instant.now();
            }
            return cachedKeys.get(kid);
        }
    }

    private boolean hasExpectedAudience(Object audClaim) {
        if (audClaim instanceof String s) {
            return expectedAudience.equals(s);
        }
        if (audClaim instanceof Collection<?> col) {
            return col.stream().anyMatch(v -> expectedAudience.equals(String.valueOf(v)));
        }
        return false;
    }

    private static Map<String, PublicKey> fetchCloudflareJwks(
            HttpClient httpClient,
            String issuer,
            ObjectMapper mapper
    ) {
        if (issuer == null || issuer.isBlank()) {
            return Collections.emptyMap();
        }
        try {
            URI uri = URI.create(issuer + "/cdn-cgi/access/certs");
            HttpRequest req = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                log.error("Cloudflare JWKS fetch failed with HTTP {}", resp.statusCode());
                return Collections.emptyMap();
            }
            JsonNode root = mapper.readTree(resp.body());
            JsonNode keys = root.path("keys");
            Map<String, PublicKey> parsed = new ConcurrentHashMap<>();
            if (keys.isArray()) {
                KeyFactory rsaFactory = KeyFactory.getInstance("RSA");
                for (JsonNode k : keys) {
                    if ("RSA".equals(k.path("kty").asText())) {
                        String kid = k.path("kid").asText("");
                        String n = k.path("n").asText("");
                        String e = k.path("e").asText("");
                        if (!kid.isBlank() && !n.isBlank() && !e.isBlank()) {
                            BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode(n));
                            BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode(e));
                            parsed.put(kid, rsaFactory.generatePublic(new RSAPublicKeySpec(modulus, exponent)));
                        }
                    }
                }
            }
            return parsed;
        } catch (Exception ex) {
            log.error("Failed to fetch or parse Cloudflare Access JWKS", ex);
            return Collections.emptyMap();
        }
    }

    private void writeError(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), ApiResponse.error(message));
    }
}
