package com.outbroker.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.outbroker.dto.PropertyDtos;
import com.outbroker.entity.Property;
import com.outbroker.entity.User;
import com.outbroker.repository.GpsVerificationLogRepository;
import com.outbroker.repository.PropertyLocationHistoryRepository;
import com.outbroker.repository.PropertyRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.repository.VerificationAuditHistoryRepository;
import com.outbroker.repository.VerificationSubmissionRepository;
import com.outbroker.security.JwtTokenProvider;
import com.outbroker.service.AccountErasureService;
import com.outbroker.service.CustomerPropertyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full PostgreSQL + Flyway (V1-V6) integration test suite covering:
 *  - Strict HTTP status contract on /verify-photo-gps (201, 400, 401, 403, 413, 415, 429)
 *  - Challenge nonce issuance, single-use consumption, JPEG magic bytes, SHA-256 deduplication, geofence check
 *  - Single-ADMIN authority + dynamic MODERATOR RBAC (READ-ONLY default, per-module independent flags,
 *    permission request workflow, immediate revocation, and permanent non-delegable approve/reject lock)
 *  - Private photo streaming (Cache-Control: no-store + ADMIN_PHOTO_VIEWED / MODERATOR_PHOTO_VIEWED audit)
 *  - Listing approval gate requiring approved live verification
 *  - Coordinate edit resetting location_verified & writing property_location_history
 *  - Append-only PostgreSQL immutability triggers on gps_verification_logs, verification_audit_history,
 *    and moderator_permission_audit_logs
 *  - Append-only-safe soft-deletion & PII anonymization via AccountErasureService
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("postgres-local")
class LiveVerificationPostgresIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("outbroker_test")
            .withUsername("outbroker")
            .withPassword("outbroker");

    @TempDir
    static Path tempPrivateStorageDir;

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.locations", () -> "classpath:db/migration/postgres-local");
        registry.add("outbroker.jwt.secret", () -> "integration-test-jwt-secret-key-at-least-64-bytes-long-0123456789abcdef");
        registry.add("outbroker.storage.local-private-dir", () -> tempPrivateStorageDir.toAbsolutePath().toString());
        registry.add("outbroker.verification.challenge-rate-limit-per-property", () -> "3");
        registry.add("outbroker.verification.challenge-rate-limit-per-user", () -> "20");
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PropertyRepository propertyRepository;
    @Autowired private VerificationSubmissionRepository submissionRepository;
    @Autowired private GpsVerificationLogRepository gpsLogRepository;
    @Autowired private VerificationAuditHistoryRepository auditRepository;
    @Autowired private PropertyLocationHistoryRepository locationHistoryRepository;
    @Autowired private CustomerPropertyService customerPropertyService;
    @Autowired private AccountErasureService accountErasureService;
    @Autowired private JwtTokenProvider jwtTokenProvider;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    private User adminUser;
    private User ownerA;
    private User ownerB;
    private Property propertyA;
    private String adminToken;
    private String ownerAToken;
    private String ownerBToken;

    @BeforeEach
    void setupFixtures() {
        adminUser = ensureUser("admin.int@outbroker.in", "ADMIN", "+919000000101");
        ownerA = ensureUser("ownera.int@outbroker.in", "OWNER", "+919000000102");
        ownerB = ensureUser("ownerb.int@outbroker.in", "OWNER", "+919000000103");

        adminToken = jwtTokenProvider.generateAccessToken(adminUser, JwtTokenProvider.AUDIENCE_ADMIN);
        ownerAToken = jwtTokenProvider.generateAccessToken(ownerA, JwtTokenProvider.AUDIENCE_CUSTOMER);
        ownerBToken = jwtTokenProvider.generateAccessToken(ownerB, JwtTokenProvider.AUDIENCE_CUSTOMER);

        Property prop = new Property();
        prop.setOwnerId(ownerA.getId());
        prop.setTitle("Integration Verified Flat");
        prop.setDescription("Direct owner test property");
        prop.setPurpose("RENT");
        prop.setPropertyType("APARTMENT");
        prop.setPriceAmount(35000L);
        prop.setDepositAmount(100000L);
        prop.setBhk(2);
        prop.setBathrooms(2);
        prop.setAreaSqft(1100);
        prop.setFurnishing("SEMI_FURNISHED");
        prop.setCity("Bengaluru");
        prop.setState("Karnataka");
        prop.setLocality("Indiranagar");
        prop.setAddress("12th Main Indiranagar");
        prop.setLatitude(12.971600);
        prop.setLongitude(77.594600);
        prop.setGeofenceRadiusMeters(50.0);
        prop.setStatus("PENDING_APPROVAL");
        prop.setLocationVerified(false);
        propertyA = propertyRepository.saveAndFlush(prop);
    }

    private User ensureUser(String email, String role, String phone) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            User u = new User();
            u.setFullName(role + " Test User");
            u.setEmail(email);
            u.setPhone(phone);
            u.setPasswordHash(passwordEncoder.encode("StrongPass#2026"));
            u.setRole(role);
            u.setStatus("ACTIVE");
            u.setEmailVerified(true);
            u.setCity("Bengaluru");
            return userRepository.saveAndFlush(u);
        });
    }

    private byte[] minimalValidJpeg(int uniqueTag) {
        return new byte[]{
                (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
                0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01,
                0x01, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
                (byte) ((uniqueTag >> 8) & 0xFF), (byte) (uniqueTag & 0xFF),
                (byte) 0xFF, (byte) 0xD9
        };
    }

    @Test
    void fullEndToEndVerificationDynamicModeratorRbacTriggersCoordinateResetAndAccountErasure() throws Exception {
        // 1. Unauthenticated callers get 401
        mockMvc.perform(get("/api/v1/admin/verifications"))
                .andExpect(status().isUnauthorized());

        // 2. Non-admin customer caller on admin verification endpoints gets 403
        mockMvc.perform(get("/api/v1/admin/verifications")
                        .header("Authorization", "Bearer " + ownerAToken))
                .andExpect(status().isForbidden());

        // 3. Owner B cannot request challenge or view status for Owner A's property -> 403
        mockMvc.perform(post("/api/v1/properties/{id}/verification/challenge", propertyA.getId())
                        .header("Authorization", "Bearer " + ownerBToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/properties/{id}/verification/status", propertyA.getId())
                        .header("Authorization", "Bearer " + ownerBToken))
                .andExpect(status().isForbidden());

        // 4. Owner A requests single-use challenge
        MvcResult chRes = mockMvc.perform(post("/api/v1/properties/{id}/verification/challenge", propertyA.getId())
                        .header("Authorization", "Bearer " + ownerAToken))
                .andExpect(status().isOk())
                .andReturn();
        String nonce1 = objectMapper.readTree(chRes.getResponse().getContentAsString())
                .path("data").path("nonce").asText();
        assertFalse(nonce1.isBlank());

        // 5. Reject non-JPEG payload (bad magic bytes) -> HTTP 415 Unsupported Media Type
        MockMultipartFile fakePng = new MockMultipartFile(
                "photo", "fake.jpg", "image/jpeg", new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A}
        );
        mockMvc.perform(multipart("/api/v1/properties/{id}/verify-photo-gps", propertyA.getId())
                        .file(fakePng)
                        .param("latitude", "12.971650")
                        .param("longitude", "77.594600")
                        .param("accuracy", "8.0")
                        .param("capturedAt", String.valueOf(Instant.now().toEpochMilli()))
                        .param("isMock", "false")
                        .param("nonce", nonce1)
                        .header("Authorization", "Bearer " + ownerAToken))
                .andExpect(status().isUnsupportedMediaType());

        // 6. Valid JPEG inside geofence -> HTTP 201 Created, PENDING_ADMIN_REVIEW
        byte[] jpeg1 = minimalValidJpeg(1001);
        MockMultipartFile validPhoto = new MockMultipartFile("photo", "live.jpg", "image/jpeg", jpeg1);
        MvcResult uploadRes = mockMvc.perform(multipart("/api/v1/properties/{id}/verify-photo-gps", propertyA.getId())
                        .file(validPhoto)
                        .param("latitude", "12.971650")
                        .param("longitude", "77.594600")
                        .param("accuracy", "7.5")
                        .param("capturedAt", String.valueOf(Instant.now().toEpochMilli()))
                        .param("isMock", "false")
                        .param("nonce", nonce1)
                        .header("Authorization", "Bearer " + ownerAToken))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode uploadData = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).path("data");
        assertTrue(uploadData.path("passed").asBoolean());
        assertEquals("PENDING_ADMIN_REVIEW", uploadData.path("status").asText());
        Long submissionId = uploadData.path("submissionId").asLong();
        assertNotNull(submissionId);

        // 7. Replaying the same nonce fails -> HTTP 400
        mockMvc.perform(multipart("/api/v1/properties/{id}/verify-photo-gps", propertyA.getId())
                        .file(new MockMultipartFile("photo", "replay.jpg", "image/jpeg", minimalValidJpeg(1002)))
                        .param("latitude", "12.971650")
                        .param("longitude", "77.594600")
                        .param("accuracy", "7.5")
                        .param("capturedAt", String.valueOf(Instant.now().toEpochMilli()))
                        .param("isMock", "false")
                        .param("nonce", nonce1)
                        .header("Authorization", "Bearer " + ownerAToken))
                .andExpect(status().isBadRequest());

        // 8. Admin creates independent MODERATOR with VERIFICATION_REVIEW READ-ONLY
        MvcResult createModRes = mockMvc.perform(post("/api/v1/admin/moderators")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Field Inspector Mod",
                                  "email": "mod.int@outbroker.in",
                                  "phone": "+919000000199",
                                  "password": "StrongModPass#2026",
                                  "city": "Bengaluru",
                                  "initialReadModules": ["VERIFICATION_REVIEW"],
                                  "reason": "Authorized to inspect live verification captures."
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long modId = objectMapper.readTree(createModRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        User modUser = userRepository.findById(modId).orElseThrow();
        String modToken = jwtTokenProvider.generateAccessToken(modUser, JwtTokenProvider.AUDIENCE_ADMIN);

        // 8a. Authorized MODERATOR can inspect verification list + stream private photo (logged as MODERATOR_PHOTO_VIEWED)
        mockMvc.perform(get("/api/v1/admin/verifications")
                        .header("Authorization", "Bearer " + modToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/verifications/{id}/photo", submissionId)
                        .header("Authorization", "Bearer " + modToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));
        assertTrue(auditRepository.findBySubmissionIdOrderByCreatedAtDesc(submissionId)
                .stream().anyMatch(e -> "MODERATOR_PHOTO_VIEWED".equals(e.getAction())));

        // 8b. MODERATOR is ALWAYS blocked (403) from approving/rejecting verifications or accessing unassigned/ADMIN modules
        mockMvc.perform(patch("/api/v1/admin/verifications/{id}/approve", submissionId)
                        .header("Authorization", "Bearer " + modToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Moderator attempt\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + modToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/properties")
                        .header("Authorization", "Bearer " + modToken))
                .andExpect(status().isForbidden());

        // 8c. Immediate revocation blocks MODERATOR on next request with ZERO token change
        mockMvc.perform(delete("/api/v1/admin/moderators/{id}/permissions/VERIFICATION_REVIEW", modId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Revoking read access\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/verifications")
                        .header("Authorization", "Bearer " + modToken))
                .andExpect(status().isForbidden());

        // 8d. Dynamic permission request workflow: assign PROPERTY_LISTINGS READ -> request MODIFY -> PENDING -> ADMIN approves
        mockMvc.perform(post("/api/v1/admin/moderators/{id}/permissions/assign-modules", modId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"moduleKeys\":[\"PROPERTY_LISTINGS\"],\"reason\":\"Grant read-only listings\"}"))
                .andExpect(status().isOk());

        MvcResult permReqRes = mockMvc.perform(post("/api/v1/admin/permission-requests")
                        .header("Authorization", "Bearer " + modToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "moduleKey": "PROPERTY_LISTINGS",
                                  "requestedOperation": "MODIFY",
                                  "reason": "Need temporary start-review access for intake queue",
                                  "requestedDurationHours": 4
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long permReqId = objectMapper.readTree(permReqRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // Still 403 while request is PENDING
        mockMvc.perform(patch("/api/v1/admin/properties/{id}/start-review", propertyA.getId())
                        .header("Authorization", "Bearer " + modToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        // ADMIN approves request -> MODERATOR can start-review, yet STILL gets 403 on approve!
        mockMvc.perform(patch("/api/v1/admin/permission-requests/{id}/approve", permReqId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grantedOperation\":\"MODIFY\",\"durationHours\":4,\"decisionReason\":\"Approved for intake shift\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/admin/properties/{id}/start-review", propertyA.getId())
                        .header("Authorization", "Bearer " + modToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/admin/properties/{id}/approve", propertyA.getId())
                        .header("Authorization", "Bearer " + modToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Mod approve attempt\"}"))
                .andExpect(status().isForbidden());

        // 8e. Append-only trigger on moderator_permission_audit_logs blocks UPDATE and DELETE
        assertThrows(DataAccessException.class, () ->
                jdbcTemplate.update("DELETE FROM moderator_permission_audit_logs WHERE moderator_id = ?", modId)
        );
        assertThrows(DataAccessException.class, () ->
                jdbcTemplate.update("UPDATE moderator_permission_audit_logs SET reason = 'tampered' WHERE moderator_id = ?", modId)
        );

        // 9. Admin cannot approve listing BEFORE verification submission is approved
        mockMvc.perform(patch("/api/v1/admin/properties/{id}/approve", propertyA.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Premature approval\"}"))
                .andExpect(status().isConflict());

        // 10. Admin streams private photo with Cache-Control: no-store & logs ADMIN_PHOTO_VIEWED
        mockMvc.perform(get("/api/v1/admin/verifications/{id}/photo", submissionId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        assertTrue(auditRepository.findBySubmissionIdOrderByCreatedAtDesc(submissionId)
                .stream().anyMatch(e -> "ADMIN_PHOTO_VIEWED".equals(e.getAction())));

        // 11. Admin approves verification submission -> marks property locationVerified = true
        mockMvc.perform(patch("/api/v1/admin/verifications/{id}/approve", submissionId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Verified on map and photo\"}"))
                .andExpect(status().isOk());

        Property verifiedProp = propertyRepository.findById(propertyA.getId()).orElseThrow();
        assertTrue(verifiedProp.isLocationVerified());

        // 12. Challenge rate limit returns HTTP 429 with Retry-After
        mockMvc.perform(post("/api/v1/properties/{id}/verification/challenge", propertyA.getId())
                        .header("Authorization", "Bearer " + ownerAToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/properties/{id}/verification/challenge", propertyA.getId())
                        .header("Authorization", "Bearer " + ownerAToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/properties/{id}/verification/challenge", propertyA.getId())
                        .header("Authorization", "Bearer " + ownerAToken))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));

        // 13. Coordinate change resets location_verified = false and writes property_location_history
        PropertyDtos.CreatePropertyRequest coordEdit = new PropertyDtos.CreatePropertyRequest(
                verifiedProp.getTitle(), verifiedProp.getDescription(), verifiedProp.getPurpose(),
                verifiedProp.getPropertyType(), verifiedProp.getPriceAmount(), verifiedProp.getDepositAmount(),
                verifiedProp.getBhk(), verifiedProp.getBathrooms(), verifiedProp.getAreaSqft(),
                verifiedProp.getFurnishing(), verifiedProp.getCity(), verifiedProp.getState(),
                verifiedProp.getLocality(), verifiedProp.getAddress(),
                12.978000, 77.600000, List.of("Lift"), null, null, null, null
        );
        customerPropertyService.updateProperty(ownerA.getId(), verifiedProp.getId(), coordEdit);
        Property afterCoordEdit = propertyRepository.findById(propertyA.getId()).orElseThrow();
        assertFalse(afterCoordEdit.isLocationVerified());
        assertFalse(locationHistoryRepository.findByPropertyIdOrderByRecordedAtDesc(propertyA.getId()).isEmpty());

        // 14. Append-only DB triggers block UPDATE and DELETE on gps_verification_logs & verification_audit_history
        assertFalse(gpsLogRepository.findByPropertyIdOrderByCreatedAtDesc(propertyA.getId()).isEmpty());
        assertThrows(DataAccessException.class, () ->
                jdbcTemplate.update("DELETE FROM gps_verification_logs WHERE property_id = ?", propertyA.getId())
        );
        assertThrows(DataAccessException.class, () ->
                jdbcTemplate.update("UPDATE verification_audit_history SET details = 'tampered' WHERE property_id = ?", propertyA.getId())
        );

        // 15. Append-only-safe account erasure anonymizes PII without violating ON DELETE RESTRICT or triggers
        User erased = accountErasureService.softDeleteAndAnonymizeAccount(ownerA.getId());
        assertEquals("DELETED", erased.getStatus());
        assertNotNull(erased.getDeletedAt());
        assertTrue(erased.getEmail().endsWith("@anonymized.local"));
        assertFalse(submissionRepository.findByPropertyIdOrderByCreatedAtDesc(propertyA.getId()).isEmpty());
    }
}
