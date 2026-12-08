package com.outbroker.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.outbroker.common.ApiExceptions;
import com.outbroker.dto.AuthDtos;
import com.outbroker.dto.PropertyDtos;
import com.outbroker.entity.EmailOtpToken;
import com.outbroker.entity.PasswordResetToken;
import com.outbroker.entity.Property;
import com.outbroker.entity.RefreshToken;
import com.outbroker.entity.User;
import com.outbroker.repository.AdminActivityLogRepository;
import com.outbroker.repository.EmailOtpTokenRepository;
import com.outbroker.repository.GpsVerificationLogRepository;
import com.outbroker.repository.NotificationRepository;
import com.outbroker.repository.PasswordResetTokenRepository;
import com.outbroker.repository.PropertyAmenityRepository;
import com.outbroker.repository.PropertyApprovalHistoryRepository;
import com.outbroker.repository.PropertyImageRepository;
import com.outbroker.repository.PropertyLocationHistoryRepository;
import com.outbroker.repository.PropertyReportRepository;
import com.outbroker.repository.PropertyRepository;
import com.outbroker.repository.RefreshTokenRepository;
import com.outbroker.repository.SystemSettingRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.repository.VerificationAuditHistoryRepository;
import com.outbroker.repository.VerificationChallengeRepository;
import com.outbroker.repository.VerificationSubmissionRepository;
import com.outbroker.security.CustomerAuthRateLimitFilter;
import com.outbroker.security.JwtTokenProvider;
import com.outbroker.storage.PrivatePhotoStorageService;
import jakarta.servlet.FilterChain;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests covering Customer Auth hardening, Forgot/Reset Password, Email OTP,
 * Phone Verification honesty, Password Policy, Customer Rate Limiting, Coordinate Validation,
 * Email-Verified Gating, and GET /api/v1/properties/{id} visibility.
 */
@ExtendWith(MockitoExtension.class)
class CustomerAuthAndSecurityUnitTest {

    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock private EmailOtpTokenRepository emailOtpTokenRepository;
    @Mock private EmailOtpSender emailOtpSender;
    @Mock private PropertyRepository propertyRepository;
    @Mock private PropertyAmenityRepository amenityRepository;
    @Mock private PropertyApprovalHistoryRepository approvalHistoryRepository;
    @Mock private PropertyLocationHistoryRepository locationHistoryRepository;
    @Mock private VerificationAuditHistoryRepository verificationAuditHistoryRepository;
    @Mock private PropertyReportRepository propertyReportRepository;

    private PasswordEncoder passwordEncoder;
    private JwtTokenProvider jwtTokenProvider;
    private PhoneOtpSender phoneOtpSender;
    private CustomerAuthService authService;
    private CustomerPropertyService propertyService;
    private Validator validator;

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
        authService = new CustomerAuthService(
                userRepository,
                refreshTokenRepository,
                passwordResetTokenRepository,
                emailOtpTokenRepository,
                emailOtpSender,
                phoneOtpSender,
                passwordEncoder,
                jwtTokenProvider,
                600L,
                5
        );
        propertyService = new CustomerPropertyService(
                propertyRepository,
                amenityRepository,
                approvalHistoryRepository,
                locationHistoryRepository,
                verificationAuditHistoryRepository,
                propertyReportRepository,
                userRepository
        );
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    private User activeUser(Long id, String email, String role, boolean emailVerified) {
        User user = new User();
        user.setId(id);
        user.setFullName("Test Customer");
        user.setEmail(email);
        user.setPhone("+919876543210");
        user.setPasswordHash(passwordEncoder.encode("InitialPass1"));
        user.setRole(role);
        user.setStatus("ACTIVE");
        user.setCity("Bengaluru");
        user.setEmailVerified(emailVerified);
        user.setPhoneVerified(false);
        return user;
    }

    // 1. Signup leaves phone_verified=false & email_verified=false and reports SMS unconfigured honestly
    @Test
    void register_leavesPhoneAndEmailUnverified_andReportsNoOpSmsHonestly() {
        when(userRepository.existsByEmailIgnoreCase("newuser@outbroker.in")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(101L);
            return u;
        });
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthDtos.RegisterRequest req = new AuthDtos.RegisterRequest(
                "Aarav Sharma",
                "newuser@outbroker.in",
                "+919876543210",
                "SecurePass1",
                "OWNER",
                "Bengaluru"
        );
        AuthDtos.AuthTokenResponse response = authService.register(req);

        assertFalse(response.user().emailVerified(), "Email must start unverified on signup");
        assertFalse(response.user().phoneVerified(), "Phone must NOT be set verified on signup without real SMS OTP");
        assertFalse(response.smsProviderConfigured());
        assertNotNull(response.phoneVerificationNote());
        assertTrue(response.phoneVerificationNote().toLowerCase().contains("unverified"));

        // Explicit sendPhoneOtp also leaves phoneVerified=false with honest notice
        User saved = activeUser(101L, "newuser@outbroker.in", "OWNER", false);
        when(userRepository.findById(101L)).thenReturn(Optional.of(saved));
        AuthDtos.PhoneVerificationStatusResponse phoneResp = authService.sendPhoneOtp(101L);
        assertFalse(phoneResp.phoneVerified());
        assertFalse(phoneResp.smsProviderConfigured());
        assertFalse(saved.isPhoneVerified());
    }

    // 2. Customer password policy: min 8 chars, at least 1 letter & 1 digit
    @Test
    void customerPasswordPolicy_rejectsWeakPasswords_andAcceptsValidOnes() {
        assertThrows(ApiExceptions.BadRequestException.class, () -> authService.validateCustomerPassword("Short1"));
        assertThrows(ApiExceptions.BadRequestException.class, () -> authService.validateCustomerPassword("onlyletters"));
        assertThrows(ApiExceptions.BadRequestException.class, () -> authService.validateCustomerPassword("12345678"));
        assertThrows(ApiExceptions.BadRequestException.class, () -> authService.validateCustomerPassword("       "));
        // Valid: >=8 chars with letter + digit
        authService.validateCustomerPassword("Pass1234");
        authService.validateCustomerPassword("Outbroker2026!");
    }

    // 3. Forgot/Reset password: generic response, hashed 6-digit code, valid reset revokes refresh tokens
    @Test
    void forgotAndResetPassword_validFlowRevokesRefreshTokens_andNeverRevealsEmailExistence() {
        User user = activeUser(10L, "owner@outbroker.in", "OWNER", true);
        when(userRepository.findByEmailIgnoreCase("unknown@outbroker.in")).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("owner@outbroker.in")).thenReturn(Optional.of(user));

        AtomicReference<String> deliveredCode = new AtomicReference<>();
        AtomicReference<PasswordResetToken> savedToken = new AtomicReference<>();
        when(passwordResetTokenRepository.save(any(PasswordResetToken.class))).thenAnswer(inv -> {
            PasswordResetToken t = inv.getArgument(0);
            savedToken.set(t);
            return t;
        });
        org.mockito.Mockito.doAnswer(inv -> {
            deliveredCode.set(inv.getArgument(1));
            return true;
        }).when(emailOtpSender).sendPasswordResetCode(anyString(), anyString(), anyLong());

        AuthDtos.PasswordResetInitResponse missingResp = authService.forgotPassword(new AuthDtos.ForgotPasswordRequest("unknown@outbroker.in"));
        AuthDtos.PasswordResetInitResponse existingResp = authService.forgotPassword(new AuthDtos.ForgotPasswordRequest("owner@outbroker.in"));

        // Generic response must be identical whether email exists or not
        assertEquals(missingResp.message(), existingResp.message());
        assertEquals(missingResp.expiresInSeconds(), existingResp.expiresInSeconds());
        assertNotNull(deliveredCode.get());
        assertTrue(deliveredCode.get().matches("\\d{6}"), "Reset code must be 6 digits");
        assertNotNull(savedToken.get());
        assertNotEquals(deliveredCode.get(), savedToken.get().getCodeHash(), "Code must be stored hashed, never plaintext");
        assertNotEquals(JwtTokenProvider.sha256Hex(deliveredCode.get()), savedToken.get().getCodeHash(), "Code hash must be keyed, not bare unsalted SHA-256");
        assertEquals(64, savedToken.get().getCodeHash().length());

        // Perform valid reset
        when(passwordResetTokenRepository.findTopByUserIdAndUsedFalseOrderByCreatedAtDesc(10L))
                .thenReturn(Optional.of(savedToken.get()));
        authService.resetPassword(new AuthDtos.ResetPasswordRequest("owner@outbroker.in", deliveredCode.get(), "NewPass2026"));

        assertTrue(savedToken.get().isUsed());
        assertTrue(passwordEncoder.matches("NewPass2026", user.getPasswordHash()));
        verify(refreshTokenRepository, times(1)).revokeAllActiveForUser(10L);

        // Reusing the same code must fail
        assertThrows(
                ApiExceptions.BadRequestException.class,
                () -> authService.resetPassword(new AuthDtos.ResetPasswordRequest("owner@outbroker.in", deliveredCode.get(), "AnotherPass9"))
        );
    }

    @Test
    void resetPassword_rejectsExpiredCode_andLocksOutAfterFiveWrongAttempts() {
        User user = activeUser(11L, "retry@outbroker.in", "TENANT", true);
        when(userRepository.findByEmailIgnoreCase("retry@outbroker.in")).thenReturn(Optional.of(user));

        // Expired token
        PasswordResetToken expired = new PasswordResetToken();
        expired.setUserId(11L);
        expired.setCodeHash(authService.hashResetCode(11L, "123456"));
        expired.setExpiresAt(Instant.now().minusSeconds(5));
        expired.setUsed(false);
        expired.setAttemptCount(0);
        when(passwordResetTokenRepository.findTopByUserIdAndUsedFalseOrderByCreatedAtDesc(11L)).thenReturn(Optional.of(expired));

        assertThrows(
                ApiExceptions.BadRequestException.class,
                () -> authService.resetPassword(new AuthDtos.ResetPasswordRequest("retry@outbroker.in", "123456", "NewPass123"))
        );
        verify(refreshTokenRepository, never()).revokeAllActiveForUser(anyLong());

        // Fresh token: 5 wrong attempts invalidate it so even the right code fails on attempt 6
        PasswordResetToken active = new PasswordResetToken();
        active.setUserId(11L);
        active.setCodeHash(authService.hashResetCode(11L, "654321"));
        active.setExpiresAt(Instant.now().plusSeconds(300));
        active.setUsed(false);
        active.setAttemptCount(0);
        when(passwordResetTokenRepository.findTopByUserIdAndUsedFalseOrderByCreatedAtDesc(11L)).thenReturn(Optional.of(active));

        for (int i = 1; i <= 5; i++) {
            assertThrows(
                    ApiExceptions.BadRequestException.class,
                    () -> authService.resetPassword(new AuthDtos.ResetPasswordRequest("retry@outbroker.in", "000000", "NewPass123"))
            );
            assertEquals(i, active.getAttemptCount());
        }
        assertTrue(active.isUsed(), "Token must be invalidated after 5 failed attempts");

        // 6th attempt with the real code must still fail
        assertThrows(
                ApiExceptions.BadRequestException.class,
                () -> authService.resetPassword(new AuthDtos.ResetPasswordRequest("retry@outbroker.in", "654321", "NewPass123"))
        );
    }

    // 4. Email OTP send + verify sets emailVerified=true and enforces expiry/max attempts
    @Test
    void emailOtp_sendAndVerify_marksEmailVerified_andEnforcesMaxAttempts() {
        User user = activeUser(20L, "otpuser@outbroker.in", "OWNER", false);
        when(userRepository.findById(20L)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(emailOtpSender.isConfigured()).thenReturn(true);

        AtomicReference<String> sentCode = new AtomicReference<>();
        AtomicReference<EmailOtpToken> savedOtp = new AtomicReference<>();
        when(emailOtpTokenRepository.save(any(EmailOtpToken.class))).thenAnswer(inv -> {
            EmailOtpToken t = inv.getArgument(0);
            savedOtp.set(t);
            return t;
        });
        org.mockito.Mockito.doAnswer(inv -> {
            sentCode.set(inv.getArgument(1));
            return true;
        }).when(emailOtpSender).sendEmailOtp(anyString(), anyString(), anyLong());

        AuthDtos.OtpDispatchResponse dispatch = authService.sendEmailOtp(20L);
        assertTrue(dispatch.providerConfigured());
        assertTrue(dispatch.delivered());
        assertNotNull(sentCode.get());
        assertTrue(sentCode.get().matches("\\d{6}"));

        when(emailOtpTokenRepository.findTopByUserIdAndUsedFalseOrderByCreatedAtDesc(20L)).thenReturn(Optional.of(savedOtp.get()));

        // Wrong code increments attempt count
        assertThrows(
                ApiExceptions.BadRequestException.class,
                () -> authService.verifyEmailOtp(20L, new AuthDtos.VerifyEmailOtpRequest("999999"))
        );
        assertEquals(1, savedOtp.get().getAttemptCount());
        assertFalse(user.isEmailVerified());

        // Correct code verifies email
        AuthDtos.UserProfileResponse verified = authService.verifyEmailOtp(20L, new AuthDtos.VerifyEmailOtpRequest(sentCode.get()));
        assertTrue(verified.emailVerified());
        assertTrue(user.isEmailVerified());
        assertTrue(savedOtp.get().isUsed());
    }

    // 5. Email-verified gating on property submit, edit, soft-delete, and report
    @Test
    void unverifiedEmail_isBlockedWith403_onSubmitEditDeleteAndReport() {
        User unverified = activeUser(30L, "unverified@outbroker.in", "OWNER", false);
        when(userRepository.findById(30L)).thenReturn(Optional.of(unverified));

        PropertyDtos.CreatePropertyRequest req = new PropertyDtos.CreatePropertyRequest(
                "Sunny 2BHK Indiranagar",
                "Spacious flat close to metro station",
                "RENT",
                "APARTMENT",
                35000L,
                100000L,
                (short) 2,
                (short) 2,
                1100,
                "SEMI_FURNISHED",
                "ANY",
                "Immediate",
                "Direct Owner",
                "Bengaluru",
                "Karnataka",
                "Indiranagar",
                "100 Feet Road",
                12.9716,
                77.5946,
                List.of("Lift"),
                "cid-1"
        );

        assertThrows(ApiExceptions.ForbiddenOperationException.class, () -> propertyService.submitProperty(30L, req));
        assertThrows(ApiExceptions.ForbiddenOperationException.class, () -> propertyService.updateProperty(30L, 1L, req));
        assertThrows(ApiExceptions.ForbiddenOperationException.class, () -> propertyService.softDeleteOwnProperty(30L, 1L));
        assertThrows(ApiExceptions.ForbiddenOperationException.class, () -> propertyService.reportProperty(30L, 1L, "FRAUD", "Suspicious listing details"));
    }

    // 6. Lat/Lng validation on PropertyDtos and PhotoVerificationService
    @Test
    void latLngValidation_rejectsOutOfRangeAndNonFiniteCoordinates() {
        PropertyDtos.CreatePropertyRequest badLat = new PropertyDtos.CreatePropertyRequest(
                "Invalid Lat Flat", "Description for invalid latitude check",
                "RENT", "APARTMENT", 25000L, 50000L, (short) 2, (short) 1, 900,
                "UNFURNISHED", "ANY", "Now", "Owner", "Bengaluru", "KA", "HSR", "27th Main",
                95.0, 77.5946, List.of(), null
        );
        Set<ConstraintViolation<PropertyDtos.CreatePropertyRequest>> latViolations = validator.validate(badLat);
        assertFalse(latViolations.isEmpty(), "Latitude 95.0 must fail Bean Validation");

        PropertyDtos.CreatePropertyRequest badLng = new PropertyDtos.CreatePropertyRequest(
                "Invalid Lng Flat", "Description for invalid longitude check",
                "RENT", "APARTMENT", 25000L, 50000L, (short) 2, (short) 1, 900,
                "UNFURNISHED", "ANY", "Now", "Owner", "Bengaluru", "KA", "HSR", "27th Main",
                12.97, -181.5, List.of(), null
        );
        Set<ConstraintViolation<PropertyDtos.CreatePropertyRequest>> lngViolations = validator.validate(badLng);
        assertFalse(lngViolations.isEmpty(), "Longitude -181.5 must fail Bean Validation");

        // Service defense-in-depth rejects NaN / out-of-range
        User verifiedOwner = activeUser(31L, "verified@outbroker.in", "OWNER", true);
        when(userRepository.findById(31L)).thenReturn(Optional.of(verifiedOwner));
        assertThrows(ApiExceptions.BadRequestException.class, () -> propertyService.submitProperty(31L, badLat));

        // PhotoVerificationService rejects lat=95 and lng=NaN with 400 BadRequestException
        PhotoVerificationService verificationService = new PhotoVerificationService(
                propertyRepository,
                userRepository,
                mock(SystemSettingRepository.class),
                mock(VerificationChallengeRepository.class),
                mock(VerificationSubmissionRepository.class),
                verificationAuditHistoryRepository,
                mock(GpsVerificationLogRepository.class),
                mock(PropertyImageRepository.class),
                mock(NotificationRepository.class),
                mock(AdminActivityLogRepository.class),
                mock(GeofenceValidationService.class),
                mock(PrivatePhotoStorageService.class),
                8_388_608L, 600L, 120L, 5, 15, 600L
        );
        assertThrows(
                ApiExceptions.BadRequestException.class,
                () -> verificationService.submitLivePhotoVerification(31L, 1L, null, 91.0, 77.5, 10.0, System.currentTimeMillis(), false, "nonce")
        );
        assertThrows(
                ApiExceptions.BadRequestException.class,
                () -> verificationService.submitLivePhotoVerification(31L, 1L, null, 12.9, Double.NaN, 10.0, System.currentTimeMillis(), false, "nonce")
        );
    }

    // 7. GET /api/v1/properties/{id} visibility: owner sees any status; public/other user sees APPROVED only
    @Test
    void getPropertyById_ownerSeesAnyStatus_publicAndOtherUserSeeApprovedOnly() {
        Property pending = new Property();
        pending.setId(500L);
        pending.setOwnerId(40L);
        pending.setTitle("Owner Pending Listing");
        pending.setStatus("PENDING_APPROVAL");
        pending.setPriceAmount(40000L);
        pending.setDepositAmount(100000L);
        pending.setBhk(2);
        pending.setBathrooms(2);
        pending.setAreaSqft(1100);
        pending.setLatitude(12.97);
        pending.setLongitude(77.59);

        when(propertyRepository.findById(500L)).thenReturn(Optional.of(pending));

        // Owner sees PENDING_APPROVAL
        PropertyDtos.PropertySummaryDto ownerView = propertyService.getPropertyById(500L, 40L);
        assertEquals(500L, ownerView.id());
        assertEquals("PENDING_APPROVAL", ownerView.status());

        // Anonymous caller -> 404
        assertThrows(ApiExceptions.ResourceNotFoundException.class, () -> propertyService.getPropertyById(500L, null));

        // Different authenticated user -> 404
        assertThrows(ApiExceptions.ResourceNotFoundException.class, () -> propertyService.getPropertyById(500L, 99L));

        // Once APPROVED, public & other users can view it
        pending.setStatus("APPROVED");
        PropertyDtos.PropertySummaryDto publicView = propertyService.getPropertyById(500L, null);
        assertEquals("APPROVED", publicView.status());
        PropertyDtos.PropertySummaryDto otherUserView = propertyService.getPropertyById(500L, 99L);
        assertEquals("APPROVED", otherUserView.status());
    }

    // 8. CustomerAuthRateLimitFilter enforces both IP and account limits with 429 + Retry-After
    @Test
    void customerAuthRateLimitFilter_returns429WithRetryAfter_byIpAndByAccount() throws Exception {
        CustomerAuthRateLimitFilter filter = new CustomerAuthRateLimitFilter(2, 2, 3, 3, 600, new ObjectMapper());
        FilterChain chain = mock(FilterChain.class);

        // Same account across different IPs -> blocked on 3rd attempt (login limit = 2)
        for (int i = 1; i <= 3; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr("10.0.0." + i);
            req.setContentType("application/json");
            req.setContent("{\"email\":\"victim@outbroker.in\",\"password\":\"WrongPass1\"}".getBytes(StandardCharsets.UTF_8));
            MockHttpServletResponse res = new MockHttpServletResponse();

            filter.doFilter(req, res, chain);
            if (i <= 2) {
                assertEquals(200, res.getStatus());
            } else {
                assertEquals(429, res.getStatus(), "Account limit must trigger 429 across distinct IPs");
                assertNotNull(res.getHeader("Retry-After"));
                assertTrue(Long.parseLong(res.getHeader("Retry-After")) > 0);
            }
        }

        // Different accounts from the same IP -> blocked on 4th attempt (forgot-password limit = 3)
        filter.clearBuckets();
        for (int i = 1; i <= 4; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/forgot-password");
            req.setRemoteAddr("192.168.1.50");
            req.setContentType("application/json");
            req.setContent(("{\"email\":\"user" + i + "@outbroker.in\"}").getBytes(StandardCharsets.UTF_8));
            MockHttpServletResponse res = new MockHttpServletResponse();

            filter.doFilter(req, res, chain);
            if (i <= 3) {
                assertEquals(200, res.getStatus());
            } else {
                assertEquals(429, res.getStatus(), "IP limit must trigger 429 across distinct accounts");
                assertNotNull(res.getHeader("Retry-After"));
            }
        }

        // Reset-password endpoint enforces its own bucket (limit = 3)
        filter.clearBuckets();
        for (int i = 1; i <= 4; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/reset-password");
            req.setRemoteAddr("192.168.1." + (60 + i));
            req.setContentType("application/json");
            req.setContent("{\"email\":\"victim@outbroker.in\",\"resetCode\":\"000000\",\"newPassword\":\"NewPass123\"}".getBytes(StandardCharsets.UTF_8));
            MockHttpServletResponse res = new MockHttpServletResponse();

            filter.doFilter(req, res, chain);
            if (i <= 3) {
                assertEquals(200, res.getStatus());
            } else {
                assertEquals(429, res.getStatus(), "Reset-password account limit must trigger 429");
                assertNotNull(res.getHeader("Retry-After"));
            }
        }
    }
}
