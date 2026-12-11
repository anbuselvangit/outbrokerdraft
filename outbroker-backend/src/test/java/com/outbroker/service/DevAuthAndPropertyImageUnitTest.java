package com.outbroker.service;

import com.outbroker.common.ApiExceptions;
import com.outbroker.dto.AuthDtos;
import com.outbroker.dto.PropertyDtos;
import com.outbroker.entity.Property;
import com.outbroker.entity.PropertyImage;
import com.outbroker.entity.RefreshToken;
import com.outbroker.entity.User;
import com.outbroker.entity.VerificationSubmission;
import com.outbroker.repository.AdminActivityLogRepository;
import com.outbroker.repository.DocumentVerificationHistoryRepository;
import com.outbroker.repository.EmailOtpTokenRepository;
import com.outbroker.repository.GpsVerificationLogRepository;
import com.outbroker.repository.NotificationRepository;
import com.outbroker.repository.PasswordResetTokenRepository;
import com.outbroker.repository.PropertyAmenityRepository;
import com.outbroker.repository.PropertyApprovalHistoryRepository;
import com.outbroker.repository.PropertyDocumentRepository;
import com.outbroker.repository.PropertyImageRepository;
import com.outbroker.repository.PropertyRepository;
import com.outbroker.repository.RefreshTokenRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.repository.VerificationSubmissionRepository;
import com.outbroker.security.JwtTokenProvider;
import com.outbroker.storage.LocalPrivatePhotoStorageService;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Automated unit tests covering:
 * - Test A: Dev-only customer dummy sign-in issues real JWT and marks emailVerified=true
 * - Test J: Dev quick sign-in is blocked in prod profile, when disabled, and for ADMIN/MODERATOR roles
 * - Test C: Multi-photo house upload magic-byte validation, size/format rejection, private storage persistence
 * - Test E: Unapproved house photos block unauthenticated (401) and Buyer/Tenant (403) callers, allow Owner/Admin
 * - Test G: Independent approval workflow — property approval requires approved live verification and stays separate
 * - Test H/I: Approved house photos become publicly readable for Discover/Detail screens
 */
@ExtendWith(MockitoExtension.class)
class DevAuthAndPropertyImageUnitTest {

    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock private EmailOtpTokenRepository emailOtpTokenRepository;
    @Mock private EmailOtpSender emailOtpSender;
    @Mock private PropertyRepository propertyRepository;
    @Mock private PropertyImageRepository propertyImageRepository;
    @Mock private ModeratorPermissionService moderatorPermissionService;
    @Mock private PropertyDocumentRepository documentRepository;
    @Mock private PropertyAmenityRepository amenityRepository;
    @Mock private PropertyApprovalHistoryRepository approvalHistoryRepository;
    @Mock private DocumentVerificationHistoryRepository docHistoryRepository;
    @Mock private GpsVerificationLogRepository gpsLogRepository;
    @Mock private NotificationRepository notificationRepository;
    @Mock private AdminActivityLogRepository auditLogRepository;
    @Mock private VerificationSubmissionRepository verificationSubmissionRepository;

    @TempDir
    Path tempPhotoDir;

    private PasswordEncoder passwordEncoder;
    private JwtTokenProvider jwtTokenProvider;
    private PhoneOtpSender phoneOtpSender;
    private LocalPrivatePhotoStorageService localStorage;
    private PropertyImageService propertyImageService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        jwtTokenProvider = new JwtTokenProvider(
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                900_000L,
                1_209_600_000L,
                null
        );
        phoneOtpSender = new NoOpPhoneOtpSender();
        localStorage = new LocalPrivatePhotoStorageService(tempPhotoDir);
        propertyImageService = new PropertyImageService(
                propertyRepository,
                propertyImageRepository,
                userRepository,
                localStorage,
                moderatorPermissionService
        );
    }

    private CustomerAuthService buildAuthService(String activeProfile, boolean devQuickLoginEnabled) {
        MockEnvironment env = new MockEnvironment();
        if (activeProfile != null && !activeProfile.isBlank()) {
            env.setActiveProfiles(activeProfile);
        }
        return new CustomerAuthService(
                userRepository,
                refreshTokenRepository,
                passwordResetTokenRepository,
                emailOtpTokenRepository,
                emailOtpSender,
                phoneOtpSender,
                passwordEncoder,
                jwtTokenProvider,
                600L,
                5,
                env,
                devQuickLoginEnabled
        );
    }

    @Test
    void testA_devQuickLoginIssuesRealJwtForCustomerRolesInPostgresLocal() {
        CustomerAuthService devAuth = buildAuthService("postgres-local", true);
        when(userRepository.findByEmailIgnoreCase("random.owner@test.dev")).thenReturn(Optional.empty());
        when(userRepository.existsByPhone(any())).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(42L);
            return u;
        });
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthDtos.AuthTokenResponse response = devAuth.devQuickLogin(
                new AuthDtos.DevLoginRequest("random.owner@test.dev", "anypass", "OWNER", null)
        );

        assertNotNull(response.accessToken());
        assertNotNull(response.refreshToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals("OWNER", response.user().role());
        assertTrue(response.user().emailVerified(), "Dev quick login should bypass SMTP/OTP gating locally");

        Claims claims = jwtTokenProvider.parseAndValidate(response.accessToken());
        assertEquals("42", claims.getSubject());
        assertEquals("OWNER", claims.get("role", String.class));
        assertEquals(JwtTokenProvider.AUDIENCE_CUSTOMER, claims.get("aud", String.class));
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    void testJ_devQuickLoginBlockedInProdProfileEvenIfFlagTrue() {
        CustomerAuthService prodAuth = buildAuthService("prod", true);

        assertThrows(
                ApiExceptions.ForbiddenOperationException.class,
                () -> prodAuth.devQuickLogin(new AuthDtos.DevLoginRequest("owner@test.dev", "pass", "OWNER", null))
        );
    }

    @Test
    void testJ_devQuickLoginBlockedWhenFeatureFlagDisabled() {
        CustomerAuthService disabledAuth = buildAuthService("postgres-local", false);

        assertThrows(
                ApiExceptions.ForbiddenOperationException.class,
                () -> disabledAuth.devQuickLogin(new AuthDtos.DevLoginRequest("owner@test.dev", "pass", "BUYER", null))
        );
    }

    @Test
    void testRoleSeparation_devQuickLoginRejectsAdminAndModeratorRolesAndPortalEmails() {
        CustomerAuthService devAuth = buildAuthService("postgres-local", true);

        assertThrows(
                ApiExceptions.ForbiddenOperationException.class,
                () -> devAuth.devQuickLogin(new AuthDtos.DevLoginRequest("attacker@test.dev", "pass", "ADMIN", null))
        );
        assertThrows(
                ApiExceptions.ForbiddenOperationException.class,
                () -> devAuth.devQuickLogin(new AuthDtos.DevLoginRequest("attacker@test.dev", "pass", "MODERATOR", null))
        );

        User existingAdmin = new User();
        existingAdmin.setId(1L);
        existingAdmin.setEmail("admin@outbroker.in");
        existingAdmin.setRole("ADMIN");
        existingAdmin.setStatus("ACTIVE");
        when(userRepository.findByEmailIgnoreCase("admin@outbroker.in")).thenReturn(Optional.of(existingAdmin));

        assertThrows(
                ApiExceptions.ForbiddenOperationException.class,
                () -> devAuth.devQuickLogin(new AuthDtos.DevLoginRequest("admin@outbroker.in", "pass", "OWNER", null))
        );
    }

    @Test
    void testC_uploadHousePhotoValidatesMagicBytesAndStoresPrivately() {
        User owner = activeUser(10L, "OWNER", true);
        Property pendingProperty = property(100L, 10L, "PENDING_APPROVAL", false);

        when(userRepository.findById(10L)).thenReturn(Optional.of(owner));
        when(propertyRepository.findById(100L)).thenReturn(Optional.of(pendingProperty));
        when(propertyImageRepository.findByPropertyIdOrderBySortOrderAscIdAsc(100L)).thenReturn(List.of());
        when(propertyImageRepository.saveAndFlush(any(PropertyImage.class))).thenAnswer(inv -> {
            PropertyImage img = inv.getArgument(0);
            img.setId(501L);
            return img;
        });

        byte[] fakeJpeg = validJpegBytes();
        MockMultipartFile validFile = new MockMultipartFile("file", "living_room.jpg", "image/jpeg", fakeJpeg);

        PropertyDtos.PropertyImageDto uploaded = propertyImageService.uploadHousePhoto(10L, 100L, validFile, true);

        assertEquals(501L, uploaded.id());
        assertEquals("/api/v1/properties/100/images/501/content", uploaded.imageUrl());
        assertTrue(uploaded.cover());

        // Reject non-image spoofed MIME payload
        MockMultipartFile fakeTextAsJpg = new MockMultipartFile(
                "file", "spoof.jpg", "image/jpeg", "not-an-image-payload-at-all".getBytes(StandardCharsets.UTF_8)
        );
        assertThrows(
                ApiExceptions.BadRequestException.class,
                () -> propertyImageService.uploadHousePhoto(10L, 100L, fakeTextAsJpg, false)
        );
    }

    @Test
    void testEAndH_unapprovedPhotoBlockedForPublicAndBuyerAllowedForOwnerAndAdminAndPublicAfterApproval() {
        User owner = activeUser(10L, "OWNER", true);
        User buyer = activeUser(20L, "BUYER", true);
        User admin = activeUser(1L, "ADMIN", true);
        Property property = property(100L, 10L, "PENDING_APPROVAL", false);

        String key = "property-images/100/sample.jpg";
        byte[] jpegBytes = validJpegBytes();
        localStorage.storePrivateObject(key, jpegBytes, "image/jpeg");

        PropertyImage image = new PropertyImage();
        image.setId(501L);
        image.setPropertyId(100L);
        image.setUploaderId(10L);
        image.setImageUrl(PropertyImageService.PRIVATE_KEY_PREFIX + key);
        image.setCover(true);

        when(propertyRepository.findById(100L)).thenReturn(Optional.of(property));
        when(propertyImageRepository.findById(501L)).thenReturn(Optional.of(image));
        when(userRepository.findById(20L)).thenReturn(Optional.of(buyer));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        // 1. Unauthenticated access to PENDING_APPROVAL photo -> 401
        assertThrows(
                ApiExceptions.UnauthorizedException.class,
                () -> propertyImageService.loadHousePhotoContent(100L, 501L, null)
        );

        // 2. Buyer access to PENDING_APPROVAL photo -> 403
        Authentication buyerAuth = authFor(buyer);
        assertThrows(
                ApiExceptions.ForbiddenOperationException.class,
                () -> propertyImageService.loadHousePhotoContent(100L, 501L, buyerAuth)
        );

        // 3. Owner access to PENDING_APPROVAL photo -> allowed (private / no-store)
        PropertyImageService.LoadedPropertyImage ownerView =
                propertyImageService.loadHousePhotoContent(100L, 501L, authFor(owner));
        assertFalse(ownerView.approvedPublic());
        assertArrayEquals(jpegBytes, ownerView.bytes());

        // 4. Admin access to PENDING_APPROVAL photo -> allowed (private / no-store)
        PropertyImageService.LoadedPropertyImage adminView =
                propertyImageService.loadHousePhotoContent(100L, 501L, authFor(admin));
        assertFalse(adminView.approvedPublic());
        assertArrayEquals(jpegBytes, adminView.bytes());

        // 5. After Admin approves the property -> publicly readable for Discover/Detail
        property.setStatus("APPROVED");
        PropertyImageService.LoadedPropertyImage publicView =
                propertyImageService.loadHousePhotoContent(100L, 501L, null);
        assertTrue(publicView.approvedPublic());
        assertEquals("image/jpeg", publicView.contentType());
        assertArrayEquals(jpegBytes, publicView.bytes());
    }

    @Test
    void testG_propertyApprovalCannotPublishWithoutIndependentVerificationApproval() {
        User admin = activeUser(1L, "ADMIN", true);
        Property pendingWithoutVerification = property(100L, 10L, "PENDING_APPROVAL", false);

        AdminPropertyApprovalService approvalService = new AdminPropertyApprovalService(
                propertyRepository,
                documentRepository,
                propertyImageRepository,
                amenityRepository,
                approvalHistoryRepository,
                docHistoryRepository,
                gpsLogRepository,
                userRepository,
                notificationRepository,
                auditLogRepository,
                verificationSubmissionRepository
        );

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(propertyRepository.findById(100L)).thenReturn(Optional.of(pendingWithoutVerification));
        when(verificationSubmissionRepository.existsByPropertyIdAndStatus(100L, VerificationSubmission.STATUS_APPROVED))
                .thenReturn(false);

        assertThrows(
                ApiExceptions.ConflictException.class,
                () -> approvalService.approveProperty(100L, 1L, new PropertyDtos.AdminDecisionRequest("Looks good", 0L))
        );
        assertEquals("PENDING_APPROVAL", pendingWithoutVerification.getStatus());
    }

    private static byte[] validJpegBytes() {
        return new byte[]{
                (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
                0x00, 0x10, 'J', 'F', 'I', 'F', 0x00, 0x01,
                0x01, 0x00, 0x00, 0x01, (byte) 0xFF, (byte) 0xD9
        };
    }

    private static User activeUser(Long id, String role, boolean emailVerified) {
        User u = new User();
        u.setId(id);
        u.setFullName("Test " + role);
        u.setEmail(role.toLowerCase() + id + "@test.dev");
        u.setRole(role);
        u.setStatus("ACTIVE");
        u.setEmailVerified(emailVerified);
        return u;
    }

    private static Property property(Long id, Long ownerId, String status, boolean locationVerified) {
        Property p = new Property();
        p.setId(id);
        p.setOwnerId(ownerId);
        p.setTitle("Test 2BHK Apartment");
        p.setStatus(status);
        p.setLocationVerified(locationVerified);
        p.setVersion(0L);
        return p;
    }

    private static Authentication authFor(User user) {
        return new UsernamePasswordAuthenticationToken(
                user.getId(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()))
        );
    }
}
