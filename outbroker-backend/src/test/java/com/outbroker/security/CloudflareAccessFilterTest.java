package com.outbroker.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CloudflareAccessFilterTest {

    private static KeyPair rsaKeyPair;
    private static final String KID = "cf-test-key-1";
    private static final String TEAM_DOMAIN = "outbroker.cloudflareaccess.com";
    private static final String EXPECTED_ISS = "https://" + TEAM_DOMAIN;
    private static final String EXPECTED_AUD = "aud-outbroker-admin-tag";

    @BeforeAll
    static void generateKeyPair() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        rsaKeyPair = gen.generateKeyPair();
    }

    private CloudflareAccessFilter buildFilter() {
        return new CloudflareAccessFilter(
                true,
                TEAM_DOMAIN,
                EXPECTED_AUD,
                "admin@outbroker.in",
                "admin@outbroker.in",
                new ObjectMapper(),
                () -> Map.of(KID, rsaKeyPair.getPublic())
        );
    }

    private String signCloudflareJwt(String email, String audience) {
        return Jwts.builder()
                .header().keyId(KID).and()
                .issuer(EXPECTED_ISS)
                .claim("aud", List.of(audience))
                .claim("email", email)
                .issuedAt(Date.from(Instant.now().minusSeconds(30)))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(rsaKeyPair.getPrivate(), Jwts.SIG.RS256)
                .compact();
    }

    @Test
    void missingHeaderOnAdminRouteReturns401() throws Exception {
        CloudflareAccessFilter filter = buildFilter();
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/admin/auth/login");
        MockHttpServletResponse res = new MockHttpServletResponse();
        AtomicBoolean passed = new AtomicBoolean(false);
        FilterChain chain = (r, s) -> passed.set(true);

        filter.doFilter(req, res, chain);

        assertFalse(passed.get());
        assertEquals(401, res.getStatus());
    }

    @Test
    void unauthorizedEmailReturns403() throws Exception {
        CloudflareAccessFilter filter = buildFilter();
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/admin/properties");
        req.addHeader("Cf-Access-Jwt-Assertion", signCloudflareJwt("intruder@example.com", EXPECTED_AUD));
        MockHttpServletResponse res = new MockHttpServletResponse();
        AtomicBoolean passed = new AtomicBoolean(false);

        filter.doFilter(req, res, (r, s) -> passed.set(true));

        assertFalse(passed.get());
        assertEquals(403, res.getStatus());
    }

    @Test
    void validRs256TokenForAllowedAdminPassesAndBindsEmail() throws Exception {
        CloudflareAccessFilter filter = buildFilter();
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/admin/properties");
        req.addHeader("Cf-Access-Jwt-Assertion", signCloudflareJwt("admin@outbroker.in", EXPECTED_AUD));
        MockHttpServletResponse res = new MockHttpServletResponse();
        AtomicBoolean passed = new AtomicBoolean(false);

        filter.doFilter(req, res, (r, s) -> passed.set(true));

        assertTrue(passed.get());
        assertEquals("admin@outbroker.in", req.getAttribute("cf.access.email"));
    }

    @Test
    void customerAndroidRoutesBypassCloudflareAdminFilter() throws Exception {
        CloudflareAccessFilter filter = buildFilter();
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        MockHttpServletResponse res = new MockHttpServletResponse();
        AtomicBoolean passed = new AtomicBoolean(false);

        filter.doFilter(req, res, (r, s) -> passed.set(true));

        assertTrue(passed.get());
        assertEquals(200, res.getStatus());
    }
}
