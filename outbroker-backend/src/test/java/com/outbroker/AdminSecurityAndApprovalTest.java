package com.outbroker;

import com.outbroker.common.ApiExceptions;
import com.outbroker.common.ApiResponse;
import com.outbroker.common.GlobalExceptionHandler;
import com.outbroker.dto.AdminAuthDtos;
import com.outbroker.dto.PropertyDtos;
import com.outbroker.entity.Property;
import com.outbroker.entity.User;
import com.outbroker.repository.AdminActivityLogRepository;
import com.outbroker.repository.PropertyAmenityRepository;
import com.outbroker.repository.PropertyApprovalHistoryRepository;
import com.outbroker.repository.PropertyLocationHistoryRepository;
import com.outbroker.repository.PropertyReportRepository;
import com.outbroker.repository.PropertyRepository;
import com.outbroker.repository.RefreshTokenRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.repository.VerificationAuditHistoryRepository;
import com.outbroker.security.JwtTokenProvider;
import com.outbroker.service.AdminAuthService;
import com.outbroker.service.CustomerPropertyService;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminSecurityAndApprovalTest {

    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private AdminActivityLogRepository auditLogRepository;
    @Mock private JwtTokenProvider jwtTokenProvider;
    @Mock private PropertyRepository propertyRepository;
    @Mock private PropertyAmenityRepository amenityRepository;
    @Mock private PropertyApprovalHistoryRepository approvalHistoryRepository;
    @Mock private PropertyLocationHistoryRepository locationHistoryRepository;
    @Mock private VerificationAuditHistoryRepository verificationAuditHistoryRepository;
    @Mock private PropertyReportRepository propertyReportRepository;

    @Test
    void globalExceptionHandlerMapsAccessDeniedTo403Not500() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        ResponseEntity<ApiResponse<Void>> forbidden =
                handler.handleSecurityAccessDenied(new AccessDeniedException("Denied"));
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatusCode());

        ResponseEntity<ApiResponse<Void>> conflict =
                handler.handleConflict(new OptimisticLockException("Stale version"));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());

        ResponseEntity<ApiResponse<Void>> rateLimited =
                handler.handleRateLimited(new ApiExceptions.TooManyRequestsException("Too many attempts"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, rateLimited.getStatusCode());

        ResponseEntity<ApiResponse<Void>> tooLarge =
                handler.handleMaxUploadSize(new MaxUploadSizeExceededException(5_242_880L));
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, tooLarge.getStatusCode());

        ResponseEntity<ApiResponse<Void>> unsupportedMedia =
                handler.handleUnsupportedMediaType(new HttpMediaTypeNotSupportedException("Unsupported image format"));
        assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, unsupportedMedia.getStatusCode());
    }

    @Test
    void c1PublicAdminSetupDisabledByDefaultWhenSetupSecretUnset() {
        MockEnvironment env = new MockEnvironment().withProperty("spring.profiles.active", "dev");
        AdminAuthService service = new AdminAuthService(
                userRepository,
                refreshTokenRepository,
                auditLogRepository,
                new BCryptPasswordEncoder(),
                jwtTokenProvider,
                env,
                "",
                "",
                "Admin",
                "+910000000001",
                "",
                false
        );

        assertFalse(service.isSecretProtectedSetupEnabled());
        AdminAuthDtos.InitialAdminSetupRequest req = new AdminAuthDtos.InitialAdminSetupRequest(
                "Attacker", "attacker@example.com", "+919999999999", "StrongPass#2026"
        );

        assertThrows(ApiExceptions.ForbiddenOperationException.class, () ->
                service.claimInitialAdmin(req, null)
        );
    }

    @Test
    void c1AdminSetupAlwaysDisabledInProdEvenWhenSetupSecretConfigured() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");

        AdminAuthService service = new AdminAuthService(
                userRepository,
                refreshTokenRepository,
                auditLogRepository,
                new BCryptPasswordEncoder(),
                jwtTokenProvider,
                prodEnv,
                "",
                "",
                "Admin",
                "+910000000001",
                "ValidDeploymentSetupSecret2026!",
                false
        );

        assertTrue(service.isProdProfile());
        assertFalse(service.isSecretProtectedSetupEnabled());
        AdminAuthDtos.InitialAdminSetupRequest req = new AdminAuthDtos.InitialAdminSetupRequest(
                "Attacker", "attacker@example.com", "+919999999999", "StrongPass#2026"
        );
        assertThrows(ApiExceptions.ForbiddenOperationException.class, () ->
                service.claimInitialAdmin(req, "ValidDeploymentSetupSecret2026!")
        );
    }

    @Test
    void c1AdminSetupLockedPermanentlyWhenAdminAlreadyExists() {
        when(userRepository.existsByRoleIgnoreCase("ADMIN")).thenReturn(true);
        MockEnvironment devEnv = new MockEnvironment();
        devEnv.setActiveProfiles("dev");

        AdminAuthService service = new AdminAuthService(
                userRepository,
                refreshTokenRepository,
                auditLogRepository,
                new BCryptPasswordEncoder(),
                jwtTokenProvider,
                devEnv,
                "",
                "",
                "Admin",
                "+910000000001",
                "ValidDeploymentSetupSecret2026!",
                false
        );

        AdminAuthDtos.InitialAdminSetupRequest req = new AdminAuthDtos.InitialAdminSetupRequest(
                "Second Admin", "second@outbroker.in", "+919999999998", "StrongPass#2026"
        );

        assertThrows(ApiExceptions.ForbiddenOperationException.class, () ->
                service.claimInitialAdmin(req, "ValidDeploymentSetupSecret2026!")
        );
    }

    @Test
    void c1StartupProvisioningDoesNotOverwriteRotatedPasswordOnNormalRestart() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        User existingAdmin = new User();
        existingAdmin.setFullName("Chief Admin");
        existingAdmin.setEmail("admin@outbroker.in");
        existingAdmin.setRole("ADMIN");
        existingAdmin.setStatus("ACTIVE");
        String rotatedHash = encoder.encode("RotatedSecret#2026");
        existingAdmin.setPasswordHash(rotatedHash);
        existingAdmin.setMustChangePassword(false);

        when(userRepository.findFirstByRoleIgnoreCase("ADMIN")).thenReturn(Optional.of(existingAdmin));

        AdminAuthService service = new AdminAuthService(
                userRepository,
                refreshTokenRepository,
                auditLogRepository,
                encoder,
                jwtTokenProvider,
                new MockEnvironment(),
                "admin@outbroker.in",
                "InitialBootstrap#2026",
                "Chief Admin",
                "+910000000001",
                "",
                false
        );

        service.ensureEnvAdminProvisioned();

        assertEquals(rotatedHash, existingAdmin.getPasswordHash());
        assertFalse(existingAdmin.isMustChangePassword());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void c1StartupProvisioningFailsSafelyOnCustomerEmailCollision() {
        when(userRepository.findFirstByRoleIgnoreCase("ADMIN")).thenReturn(Optional.empty());
        when(userRepository.existsByEmailIgnoreCase("conflict@outbroker.in")).thenReturn(true);

        AdminAuthService service = new AdminAuthService(
                userRepository,
                refreshTokenRepository,
                auditLogRepository,
                new BCryptPasswordEncoder(),
                jwtTokenProvider,
                new MockEnvironment(),
                "conflict@outbroker.in",
                "BootstrapSecret#2026",
                "Admin",
                "+910000000001",
                "",
                false
        );

        assertThrows(IllegalStateException.class, service::ensureEnvAdminProvisioned);
    }

    @Test
    void c2CustomerPropertySubmissionForcesPendingApprovalAndDeduplicatesOfflineRetry() {
        User seller = new User();
        seller.setFullName("Priya Seller");
        seller.setEmail("seller@outbroker.in");
        seller.setRole("SELLER");
        seller.setStatus("ACTIVE");
        seller.setEmailVerified(true);

        when(userRepository.findById(42L)).thenReturn(Optional.of(seller));
        when(propertyRepository.findByOwnerIdAndClientSubmissionId(42L, "sub-uuid-001")).thenReturn(Optional.empty());
        when(propertyRepository.saveAndFlush(any(Property.class))).thenAnswer(inv -> inv.getArgument(0));

        CustomerPropertyService service = new CustomerPropertyService(
                propertyRepository,
                amenityRepository,
                approvalHistoryRepository,
                locationHistoryRepository,
                verificationAuditHistoryRepository,
                propertyReportRepository,
                userRepository
        );

        PropertyDtos.CreatePropertyRequest req = new PropertyDtos.CreatePropertyRequest(
                "Koramangala 2BHK",
                "Direct seller apartment",
                "SALE",
                "APARTMENT",
                8500000L,
                0L,
                2,
                2,
                1150,
                "SEMI_FURNISHED",
                "Bengaluru",
                "Karnataka",
                "Koramangala",
                "80 Feet Road",
                12.9352,
                77.6245,
                List.of("Lift", "Security"),
                null,
                null,
                null,
                "sub-uuid-001"
        );

        PropertyDtos.PropertySummaryDto result = service.submitProperty(42L, req);
        assertEquals("PENDING_APPROVAL", result.status());
        assertFalse(result.verifiedBadge());
        assertEquals("sub-uuid-001", result.clientSubmissionId());

        // Offline retry with same clientSubmissionId returns existing record instead of inserting duplicate
        Property existing = new Property();
        existing.setOwnerId(42L);
        existing.setTitle("Koramangala 2BHK");
        existing.setDescription("Direct seller apartment");
        existing.setPurpose("SALE");
        existing.setPropertyType("APARTMENT");
        existing.setPriceAmount(8500000L);
        existing.setDepositAmount(0L);
        existing.setBhk(2);
        existing.setBathrooms(2);
        existing.setAreaSqft(1150);
        existing.setFurnishing("SEMI_FURNISHED");
        existing.setCity("Bengaluru");
        existing.setState("Karnataka");
        existing.setLocality("Koramangala");
        existing.setAddress("80 Feet Road");
        existing.setLatitude(12.9352);
        existing.setLongitude(77.6245);
        existing.setStatus("PENDING_APPROVAL");
        existing.setClientSubmissionId("sub-uuid-001");

        when(propertyRepository.findByOwnerIdAndClientSubmissionId(42L, "sub-uuid-001"))
                .thenReturn(Optional.of(existing));

        PropertyDtos.PropertySummaryDto deduped = service.submitProperty(42L, req);
        assertEquals("sub-uuid-001", deduped.clientSubmissionId());
        assertEquals("PENDING_APPROVAL", deduped.status());
    }
}
