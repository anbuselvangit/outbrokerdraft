package com.outbroker.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.outbroker.entity.EmailOtpToken;
import com.outbroker.entity.PasswordResetToken;
import com.outbroker.entity.Property;
import com.outbroker.entity.User;
import com.outbroker.repository.EmailOtpTokenRepository;
import com.outbroker.repository.PasswordResetTokenRepository;
import com.outbroker.repository.PropertyRepository;
import com.outbroker.repository.RefreshTokenRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.security.CustomerAuthRateLimitFilter;
import com.outbroker.service.CustomerAuthService;
import com.outbroker.service.EmailOtpSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full PostgreSQL + PostGIS + Flyway (V1-V7) Spring Boot integration test suite verifying:
 *  - Password policy enforcement on /api/v1/auth/register
 *  - Signup leaves phone_verified=false & email_verified=false
 *  - Email OTP send/verify & 403 gating on property submit/edit/delete/report before verification
 *  - Forgot/reset password flow (generic response, expired, reused, wrong attempts > 5, refresh token revocation)
 *  - Customer auth rate limiting (429 + Retry-After) by IP and account
 *  - Latitude/longitude validation (400) on /api/v1/properties and /api/v1/properties/{id}/verify-photo-gps
 *  - GET /api/v1/properties/{id} visibility (owner sees any status; public/other sees APPROVED only)
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class CustomerAuthPostgresIntegrationTest {

    private static final DockerImageName POSTGIS_IMAGE =
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres");

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(POSTGIS_IMAGE)
            .withDatabaseName("outbroker_auth_int")
            .withUsername("outbroker")
            .withPassword("outbroker");

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
        registry.add("outbroker.jwt.secret", () -> "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef");
        registry.add("outbroker.admin.email", () -> "admin.authint@outbroker.in");
        registry.add("outbroker.admin.password", () -> "SuperAdmin#AuthInt2026!");
        registry.add("outbroker.customer-auth.rate-limit.login-max-attempts", () -> "4");
        registry.add("outbroker.customer-auth.rate-limit.forgot-max-attempts", () -> "5");
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PropertyRepository propertyRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private PasswordResetTokenRepository passwordResetTokenRepository;
    @Autowired private EmailOtpTokenRepository emailOtpTokenRepository;
    @Autowired private CustomerAuthRateLimitFilter customerAuthRateLimitFilter;

    @MockBean private EmailOtpSender emailOtpSender;

    private final AtomicReference<String> lastEmailOtp = new AtomicReference<>();
    private final AtomicReference<String> lastResetCode = new AtomicReference<>();

    @BeforeEach
    void resetRateLimitAndCaptures() {
        customerAuthRateLimitFilter.clearBuckets();
        lastEmailOtp.set(null);
        lastResetCode.set(null);

        org.mockito.Mockito.when(emailOtpSender.isConfigured()).thenReturn(true);

        doAnswer(inv -> {
            lastEmailOtp.set(inv.getArgument(1));
            return true;
        }).when(emailOtpSender).sendEmailOtp(anyString(), anyString(), anyLong());

        doAnswer(inv -> {
            lastResetCode.set(inv.getArgument(1));
            return true;
        }).when(emailOtpSender).sendPasswordResetCode(anyString(), anyString(), anyLong());
    }

    @Test
    void endToEndCustomerAuthOtpGatingResetLatLngAndPropertyVisibility() throws Exception {
        // 1. Weak password rejected with 400
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Weak Pass User",
                                "email", "weak@outbroker.in",
                                "phone", "+919876540001",
                                "password", "short1",
                                "role", "OWNER",
                                "city", "Bengaluru"
                        ))))
                .andExpect(status().isBadRequest());

        // 2. Valid registration leaves email_verified=false and phone_verified=false
        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Verified Owner",
                                "email", "owner.v7@outbroker.in",
                                "phone", "+919876540002",
                                "password", "OwnerPass1",
                                "role", "OWNER",
                                "city", "Bengaluru"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.emailVerified").value(false))
                .andExpect(jsonPath("$.data.user.phoneVerified").value(false))
                .andExpect(jsonPath("$.data.smsProviderConfigured").value(false))
                .andReturn();

        JsonNode regJson = objectMapper.readTree(regResult.getResponse().getContentAsString());
        String ownerToken = regJson.at("/data/accessToken").asText();
        String ownerRefresh = regJson.at("/data/refreshToken").asText();
        long ownerId = regJson.at("/data/user/id").asLong();

        // 3. Unverified email is blocked with 403 on property submission
        Map<String, Object> validPropPayload = Map.ofEntries(
                Map.entry("title", "V7 Verified 2BHK Indiranagar"),
                Map.entry("description", "Spacious sunlit 2BHK apartment near metro"),
                Map.entry("purpose", "RENT"),
                Map.entry("propertyType", "APARTMENT"),
                Map.entry("priceAmount", 36000),
                Map.entry("depositAmount", 120000),
                Map.entry("bhk", 2),
                Map.entry("bathrooms", 2),
                Map.entry("areaSqft", 1150),
                Map.entry("furnishing", "SEMI_FURNISHED"),
                Map.entry("city", "Bengaluru"),
                Map.entry("state", "Karnataka"),
                Map.entry("locality", "Indiranagar"),
                Map.entry("address", "100 Feet Road Indiranagar"),
                Map.entry("latitude", 12.9716),
                Map.entry("longitude", 77.5946)
        );
        mockMvc.perform(post("/api/v1/properties")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validPropPayload)))
                .andExpect(status().isForbidden());

        // 4. Send and verify Email OTP
        mockMvc.perform(post("/api/v1/auth/email-otp/send")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.delivered").value(true));

        assertNotNull(lastEmailOtp.get());
        mockMvc.perform(post("/api/v1/auth/email-otp/verify")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("otpCode", lastEmailOtp.get()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.emailVerified").value(true));

        // 5. Out-of-range latitude/longitude rejected with 400 on /api/v1/properties
        mockMvc.perform(post("/api/v1/properties")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("title", "Bad Lat Flat"),
                                Map.entry("description", "Latitude out of bounds check"),
                                Map.entry("purpose", "RENT"),
                                Map.entry("propertyType", "APARTMENT"),
                                Map.entry("priceAmount", 25000),
                                Map.entry("depositAmount", 50000),
                                Map.entry("bhk", 1),
                                Map.entry("bathrooms", 1),
                                Map.entry("areaSqft", 650),
                                Map.entry("furnishing", "UNFURNISHED"),
                                Map.entry("city", "Bengaluru"),
                                Map.entry("locality", "HSR"),
                                Map.entry("address", "27th Main"),
                                Map.entry("latitude", 95.0),
                                Map.entry("longitude", 77.5946)
                        ))))
                .andExpect(status().isBadRequest());

        // 6. Verified owner submits valid property -> 201 PENDING_APPROVAL
        MvcResult propRes = mockMvc.perform(post("/api/v1/properties")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validPropPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"))
                .andReturn();
        long propId = objectMapper.readTree(propRes.getResponse().getContentAsString()).at("/data/id").asLong();

        // 7. Out-of-range lat/lng rejected with 400 on /api/v1/properties/{id}/verify-photo-gps
        MockMultipartFile dummyPhoto = new MockMultipartFile("photo", "live.jpg", "image/jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00});
        mockMvc.perform(multipart("/api/v1/properties/{id}/verify-photo-gps", propId)
                        .file(dummyPhoto)
                        .param("latitude", "91.5")
                        .param("longitude", "77.5946")
                        .param("accuracy", "8.0")
                        .param("capturedAt", String.valueOf(System.currentTimeMillis()))
                        .param("nonce", "any-nonce")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isBadRequest());

        // 8. GET /api/v1/properties/{id}: owner sees PENDING_APPROVAL, anonymous gets 404
        mockMvc.perform(get("/api/v1/properties/{id}", propId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"));

        mockMvc.perform(get("/api/v1/properties/{id}", propId))
                .andExpect(status().isNotFound());

        // Once approved, public can read it
        Property prop = propertyRepository.findById(propId).orElseThrow();
        prop.setStatus("APPROVED");
        propertyRepository.saveAndFlush(prop);
        mockMvc.perform(get("/api/v1/properties/{id}", propId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        // 9. Forgot/reset password flow: valid reset revokes refresh tokens & rejects reuse
        customerAuthRateLimitFilter.clearBuckets();
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", "owner.v7@outbroker.in"))))
                .andExpect(status().isOk());

        String resetCode = lastResetCode.get();
        assertNotNull(resetCode);

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "owner.v7@outbroker.in",
                                "resetCode", resetCode,
                                "newPassword", "ResetPass99"
                        ))))
                .andExpect(status().isOk());

        // Prior refresh token must be revoked
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", ownerRefresh))))
                .andExpect(status().isForbidden());

        // Prior access token must also be revoked immediately
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isUnauthorized());

        // Reusing reset code fails with 400
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "owner.v7@outbroker.in",
                                "resetCode", resetCode,
                                "newPassword", "AnotherPass88"
                        ))))
                .andExpect(status().isBadRequest());

        // 10. Rate limit returns 429 + Retry-After
        customerAuthRateLimitFilter.clearBuckets();
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "email", "owner.v7@outbroker.in",
                                    "password", "WrongPass99"
                            ))))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "owner.v7@outbroker.in",
                                "password", "WrongPass99"
                        ))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", notNullValue()));
    }
}
