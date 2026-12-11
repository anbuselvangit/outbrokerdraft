package com.outbroker.service;

import com.outbroker.common.ApiExceptions;
import com.outbroker.dto.AuthDtos;
import com.outbroker.entity.EmailOtpToken;
import com.outbroker.entity.PasswordResetToken;
import com.outbroker.entity.RefreshToken;
import com.outbroker.entity.User;
import com.outbroker.entity.UserRole;
import com.outbroker.repository.EmailOtpTokenRepository;
import com.outbroker.repository.PasswordResetTokenRepository;
import com.outbroker.repository.RefreshTokenRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.security.JwtTokenProvider;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Customer authentication service for the OUTBROKER Android App
 * (TENANT, BUYER, OWNER, SELLER, BROKER).
 * Explicitly blocks ADMIN and MODERATOR accounts so Admin authentication stays strictly isolated.
 */
@Service
public class CustomerAuthService {

    public static final String GENERIC_FORGOT_PASSWORD_MESSAGE =
            "If an account exists for that email address, a 6-digit password reset code has been sent.";

    private static final Pattern CUSTOMER_PASSWORD_PATTERN = Pattern.compile(AuthDtos.CUSTOMER_PASSWORD_REGEX);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final EmailOtpTokenRepository emailOtpTokenRepository;
    private final EmailOtpSender emailOtpSender;
    private final PhoneOtpSender phoneOtpSender;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final long codeTtlSeconds;
    private final int maxCodeAttempts;
    private final Environment environment;
    private final boolean devQuickLoginEnabled;

    public CustomerAuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            EmailOtpTokenRepository emailOtpTokenRepository,
            EmailOtpSender emailOtpSender,
            PhoneOtpSender phoneOtpSender,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            long codeTtlSeconds,
            int maxCodeAttempts
    ) {
        this(userRepository, refreshTokenRepository, passwordResetTokenRepository, emailOtpTokenRepository,
                emailOtpSender, phoneOtpSender, passwordEncoder, jwtTokenProvider,
                codeTtlSeconds, maxCodeAttempts, null, false);
    }

    @Autowired
    public CustomerAuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            EmailOtpTokenRepository emailOtpTokenRepository,
            EmailOtpSender emailOtpSender,
            PhoneOtpSender phoneOtpSender,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            @Value("${outbroker.customer-auth.code-ttl-seconds:600}") long codeTtlSeconds,
            @Value("${outbroker.customer-auth.max-code-attempts:5}") int maxCodeAttempts,
            Environment environment,
            @Value("${outbroker.customer-auth.dev-quick-login-enabled:false}") boolean devQuickLoginEnabled
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.emailOtpTokenRepository = emailOtpTokenRepository;
        this.emailOtpSender = emailOtpSender;
        this.phoneOtpSender = phoneOtpSender;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.codeTtlSeconds = Math.max(60L, codeTtlSeconds);
        this.maxCodeAttempts = Math.max(1, maxCodeAttempts);
        this.environment = environment;
        this.devQuickLoginEnabled = devQuickLoginEnabled;
    }

    @Transactional
    public AuthDtos.AuthTokenResponse register(AuthDtos.RegisterRequest req) {
        UserRole parsedRole = UserRole.parse(req.role())
                .filter(UserRole::isCustomerRole)
                .orElseThrow(() -> new ApiExceptions.ForbiddenOperationException(
                        "Customer registration supports TENANT, BUYER, OWNER, SELLER, or BROKER only."
                ));
        validateCustomerPassword(req.password());

        String role = parsedRole.name();
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        String phone = req.phone().trim();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiExceptions.ConflictException("Email address is already registered.");
        }
        if (userRepository.existsByPhone(phone)) {
            throw new ApiExceptions.ConflictException("Phone number is already registered.");
        }

        User user = new User();
        user.setFullName(req.fullName().trim());
        user.setEmail(email);
        user.setPhone(phone);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(role);
        user.setStatus("ACTIVE");
        user.setCity(req.city() == null || req.city().isBlank() ? "Bengaluru" : req.city().trim());
        user.setEmailVerified(false);
        // Never fake phone verification at registration; stays false until verified via a real SMS provider.
        user.setPhoneVerified(false);

        User saved = userRepository.save(user);
        return issueCustomerTokens(saved);
    }

    @Transactional
    public AuthDtos.AuthTokenResponse login(AuthDtos.LoginRequest req) {
        User user = userRepository.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> new ApiExceptions.BadRequestException("Invalid email or password."));
        if (isPortalAccount(user)) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Administrator and moderator accounts must sign in on the OUTBROKER Admin Web Dashboard."
            );
        }
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new ApiExceptions.BadRequestException("Invalid email or password.");
        }
        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Account has been suspended.");
        }
        return issueCustomerTokens(user);
    }

    /**
     * Development-only customer quick sign-in (postgres-local / dev profiles only).
     * - Unconditionally rejected (HTTP 403) when prod profile is active or flag is disabled.
     * - Strictly restricted to customer roles (OWNER, BUYER, TENANT, SELLER, BROKER).
     * - Never creates or impersonates ADMIN or MODERATOR accounts.
     * - Issues a real signed customer JWT + persisted refresh token and marks emailVerified=true
     *   for local testing without SMTP/OTP friction.
     */
    @Transactional
    public AuthDtos.AuthTokenResponse devQuickLogin(AuthDtos.DevLoginRequest req) {
        if (isProdProfile() || !devQuickLoginEnabled) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Development quick sign-in is disabled in this environment."
            );
        }
        String rawEmail = req.email() == null ? "" : req.email().trim().toLowerCase(Locale.ROOT);
        String rawPassword = req.password() == null ? "" : req.password();
        if (rawEmail.isBlank() || rawPassword.isBlank()) {
            throw new ApiExceptions.BadRequestException("Email and password are required.");
        }
        String compactEmail = rawEmail.replaceAll("\\s+", "");
        String normalizedEmail = compactEmail.contains("@") ? compactEmail : compactEmail + "@dev.outbroker.local";
        if (normalizedEmail.length() > 160) {
            throw new ApiExceptions.BadRequestException("Email address is too long.");
        }

        String requestedRoleRaw = (req.role() == null || req.role().isBlank()) ? "OWNER" : req.role().trim();
        UserRole parsedRole = UserRole.parse(requestedRoleRaw)
                .filter(UserRole::isCustomerRole)
                .orElseThrow(() -> new ApiExceptions.ForbiddenOperationException(
                        "Development sign-in supports customer roles only (OWNER, BUYER, TENANT, SELLER, BROKER)."
                ));

        Optional<User> existingOpt = userRepository.findByEmailIgnoreCase(normalizedEmail);
        if (existingOpt.isPresent()) {
            User existing = existingOpt.get();
            if (isPortalAccount(existing)) {
                throw new ApiExceptions.ForbiddenOperationException(
                        "Administrator and moderator accounts cannot use development customer sign-in."
                );
            }
            if (!"ACTIVE".equalsIgnoreCase(existing.getStatus())) {
                throw new ApiExceptions.ForbiddenOperationException("Account has been suspended.");
            }
            existing.setRole(parsedRole.name());
            existing.setEmailVerified(true);
            User updated = userRepository.save(existing);
            return issueCustomerTokens(updated);
        }

        String displayName = (req.fullName() != null && !req.fullName().isBlank())
                ? req.fullName().trim()
                : deriveDisplayNameFromEmail(normalizedEmail, parsedRole.name());

        User user = new User();
        user.setFullName(displayName);
        user.setEmail(normalizedEmail);
        user.setPhone(generateUniqueDevPhone());
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(parsedRole.name());
        user.setStatus("ACTIVE");
        user.setCity("Bengaluru");
        user.setEmailVerified(true);
        user.setPhoneVerified(false);

        User saved = userRepository.save(user);
        return issueCustomerTokens(saved);
    }

    private boolean isProdProfile() {
        return environment != null && environment.acceptsProfiles(Profiles.of("prod"));
    }

    private String generateUniqueDevPhone() {
        for (int i = 0; i < 20; i++) {
            long suffix = 10_000_000L + (Math.abs(SECURE_RANDOM.nextLong()) % 90_000_000L);
            String candidate = "+9199" + suffix;
            if (!userRepository.existsByPhone(candidate)) {
                return candidate;
            }
        }
        return "+9199" + String.format(Locale.US, "%08d", System.nanoTime() % 100_000_000L);
    }

    private static String deriveDisplayNameFromEmail(String email, String roleName) {
        int at = email.indexOf('@');
        String local = at > 0 ? email.substring(0, at) : email;
        String cleaned = local.replaceAll("[^a-zA-Z0-9]+", " ").trim();
        if (cleaned.length() < 2) {
            return "Dev Test " + roleName;
        }
        return Character.toUpperCase(cleaned.charAt(0)) + cleaned.substring(1);
    }

    @Transactional
    public AuthDtos.AuthTokenResponse refresh(AuthDtos.RefreshTokenRequest req) {
        Claims claims;
        try {
            claims = jwtTokenProvider.parseAndValidate(req.refreshToken().trim());
        } catch (JwtException | IllegalArgumentException ex) {
            throw new ApiExceptions.ForbiddenOperationException("Invalid or expired refresh token.");
        }
        if (!"REFRESH".equals(claims.get("type", String.class))
                || !JwtTokenProvider.AUDIENCE_CUSTOMER.equals(claims.get("aud", String.class))) {
            throw new ApiExceptions.ForbiddenOperationException("Refresh token is not valid for the customer app.");
        }

        String hash = JwtTokenProvider.sha256Hex(req.refreshToken().trim());
        RefreshToken token = refreshTokenRepository.findByTokenHashAndRevokedFalse(hash)
                .orElseThrow(() -> new ApiExceptions.ForbiddenOperationException("Refresh token revoked."));
        if (token.getExpiresAt().isBefore(Instant.now())) {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
            throw new ApiExceptions.ForbiddenOperationException("Refresh token expired.");
        }

        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("User not found."));
        if (isPortalAccount(user) || !"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
            throw new ApiExceptions.ForbiddenOperationException("Customer session is no longer active.");
        }

        token.setRevoked(true);
        refreshTokenRepository.save(token);
        return issueCustomerTokens(user);
    }

    @Transactional
    public void logout(Long userId) {
        refreshTokenRepository.revokeAllActiveForUser(userId);
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserProfileResponse getProfile(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("User not found."));
        return toProfile(user);
    }

    /**
     * Initiates password reset using password_reset_tokens (V3 + V7).
     * Always returns an identical generic response regardless of whether the email exists.
     */
    @Transactional
    public AuthDtos.PasswordResetInitResponse forgotPassword(AuthDtos.ForgotPasswordRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        Optional<User> optUser = userRepository.findByEmailIgnoreCase(email);
        if (optUser.isPresent()) {
            User user = optUser.get();
            if (!isPortalAccount(user) && "ACTIVE".equalsIgnoreCase(user.getStatus())) {
                passwordResetTokenRepository.invalidateActiveForUser(user.getId());

                String code = generateSixDigitCode();
                PasswordResetToken token = new PasswordResetToken();
                token.setUserId(user.getId());
                token.setCodeHash(hashResetCode(user.getId(), code));
                token.setExpiresAt(Instant.now().plusSeconds(codeTtlSeconds));
                token.setUsed(false);
                token.setAttemptCount(0);
                passwordResetTokenRepository.save(token);

                long expiryMinutes = Math.max(1L, codeTtlSeconds / 60L);
                emailOtpSender.sendPasswordResetCode(user.getEmail(), code, expiryMinutes);
            }
        }
        return new AuthDtos.PasswordResetInitResponse(GENERIC_FORGOT_PASSWORD_MESSAGE, codeTtlSeconds);
    }

    /**
     * Completes password reset with single-use keyed-HMAC hashed 6-digit code, 10-minute expiry,
     * max 5 attempts, and immediate revocation of all active session/refresh tokens.
     * Uses noRollbackFor = BadRequestException so failed attempt counts persist atomically.
     */
    @Transactional(noRollbackFor = ApiExceptions.BadRequestException.class)
    public void resetPassword(AuthDtos.ResetPasswordRequest req) {
        validateCustomerPassword(req.newPassword());

        String normalizedCode = req.resetCode() == null ? "" : req.resetCode().trim();
        if (!normalizedCode.matches("^[0-9]{6}$")) {
            throw new ApiExceptions.BadRequestException("Invalid or expired password reset code.");
        }

        String email = req.email().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(email)
                .filter(u -> !isPortalAccount(u) && "ACTIVE".equalsIgnoreCase(u.getStatus()))
                .orElseThrow(() -> new ApiExceptions.BadRequestException("Invalid or expired password reset code."));

        PasswordResetToken token = passwordResetTokenRepository
                .findTopByUserIdAndUsedFalseOrderByCreatedAtDesc(user.getId())
                .orElseThrow(() -> new ApiExceptions.BadRequestException("Invalid or expired password reset code."));

        Instant now = Instant.now();
        if (token.isUsed() || !token.getExpiresAt().isAfter(now)) {
            token.setUsed(true);
            passwordResetTokenRepository.saveAndFlush(token);
            throw new ApiExceptions.BadRequestException("Invalid or expired password reset code.");
        }

        if (token.getAttemptCount() >= maxCodeAttempts) {
            token.setUsed(true);
            passwordResetTokenRepository.saveAndFlush(token);
            throw new ApiExceptions.BadRequestException(
                    "Maximum verification attempts exceeded. Please request a new reset code."
            );
        }

        String candidateHash = hashResetCode(user.getId(), normalizedCode);
        if (!constantTimeEquals(token.getCodeHash(), candidateHash)) {
            int nextAttempts = token.getAttemptCount() + 1;
            token.setAttemptCount(nextAttempts);
            if (nextAttempts >= maxCodeAttempts) {
                token.setUsed(true);
            }
            passwordResetTokenRepository.saveAndFlush(token);
            if (nextAttempts >= maxCodeAttempts) {
                throw new ApiExceptions.BadRequestException(
                        "Maximum verification attempts exceeded. Please request a new reset code."
                );
            }
            throw new ApiExceptions.BadRequestException("Invalid or expired password reset code.");
        }

        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);

        token.setUsed(true);
        passwordResetTokenRepository.save(token);
        passwordResetTokenRepository.invalidateActiveForUser(user.getId());

        // Immediately revoke all active customer refresh and session tokens after password reset
        refreshTokenRepository.revokeAllActiveForUser(user.getId());
    }

    public String hashResetCode(Long userId, String sixDigitCode) {
        return jwtTokenProvider.hmacSha256Hex("pwd-reset:" + userId + ":" + sixDigitCode);
    }

    @Transactional
    public AuthDtos.OtpDispatchResponse sendEmailOtp(Long userId) {
        User user = requireActiveCustomer(userId);
        if (user.isEmailVerified()) {
            return new AuthDtos.OtpDispatchResponse(
                    "Your email address is already verified.",
                    false,
                    emailOtpSender.isConfigured(),
                    0L
            );
        }

        emailOtpTokenRepository.invalidateActiveForUser(user.getId());

        String code = generateSixDigitCode();
        EmailOtpToken token = new EmailOtpToken();
        token.setUserId(user.getId());
        token.setCodeHash(JwtTokenProvider.sha256Hex(code));
        token.setExpiresAt(Instant.now().plusSeconds(codeTtlSeconds));
        token.setUsed(false);
        token.setAttemptCount(0);
        emailOtpTokenRepository.save(token);

        boolean configured = emailOtpSender.isConfigured();
        long expiryMinutes = Math.max(1L, codeTtlSeconds / 60L);
        boolean delivered = configured && emailOtpSender.sendEmailOtp(user.getEmail(), code, expiryMinutes);

        String message;
        if (delivered) {
            message = "A 6-digit verification code has been sent to " + user.getEmail() + ".";
        } else if (!configured) {
            message = "SMTP email delivery is not configured on this server. Email verification remains pending.";
        } else {
            message = "Unable to deliver verification email right now. Please try again later.";
        }
        return new AuthDtos.OtpDispatchResponse(message, delivered, configured, codeTtlSeconds);
    }

    @Transactional(noRollbackFor = ApiExceptions.BadRequestException.class)
    public AuthDtos.UserProfileResponse verifyEmailOtp(Long userId, AuthDtos.VerifyEmailOtpRequest req) {
        User user = requireActiveCustomer(userId);
        if (user.isEmailVerified()) {
            return toProfile(user);
        }

        EmailOtpToken token = emailOtpTokenRepository
                .findTopByUserIdAndUsedFalseOrderByCreatedAtDesc(user.getId())
                .orElseThrow(() -> new ApiExceptions.BadRequestException("Invalid or expired email verification code."));

        Instant now = Instant.now();
        if (token.isUsed() || token.getExpiresAt().isBefore(now)) {
            token.setUsed(true);
            emailOtpTokenRepository.saveAndFlush(token);
            throw new ApiExceptions.BadRequestException("Email verification code has expired or was already used.");
        }

        if (token.getAttemptCount() >= maxCodeAttempts) {
            token.setUsed(true);
            emailOtpTokenRepository.saveAndFlush(token);
            throw new ApiExceptions.BadRequestException(
                    "Maximum verification attempts exceeded. Please request a new email OTP."
            );
        }

        String candidateHash = JwtTokenProvider.sha256Hex(req.otpCode().trim());
        if (!constantTimeEquals(token.getCodeHash(), candidateHash)) {
            int nextAttempts = token.getAttemptCount() + 1;
            token.setAttemptCount(nextAttempts);
            if (nextAttempts >= maxCodeAttempts) {
                token.setUsed(true);
            }
            emailOtpTokenRepository.saveAndFlush(token);
            if (nextAttempts >= maxCodeAttempts) {
                throw new ApiExceptions.BadRequestException(
                        "Maximum verification attempts exceeded. Please request a new email OTP."
                );
            }
            throw new ApiExceptions.BadRequestException("Invalid email verification code.");
        }

        token.setUsed(true);
        emailOtpTokenRepository.save(token);

        user.setEmailVerified(true);
        return toProfile(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public AuthDtos.PhoneVerificationStatusResponse sendPhoneOtp(Long userId) {
        User user = requireActiveCustomer(userId);
        if (user.isPhoneVerified()) {
            return new AuthDtos.PhoneVerificationStatusResponse(
                    true,
                    phoneOtpSender.isConfigured(),
                    "Your phone number is already verified."
            );
        }
        if (!phoneOtpSender.isConfigured()) {
            return new AuthDtos.PhoneVerificationStatusResponse(
                    false,
                    false,
                    "No SMS provider is configured. Phone number remains unverified (phoneVerified=false)."
            );
        }
        String code = generateSixDigitCode();
        PhoneOtpSender.PhoneOtpDeliveryResult result = phoneOtpSender.sendPhoneOtp(user.getPhone(), code);
        return new AuthDtos.PhoneVerificationStatusResponse(
                false,
                result.providerConfigured(),
                result.message()
        );
    }

    public static void validateCustomerPassword(String password) {
        if (password == null || !CUSTOMER_PASSWORD_PATTERN.matcher(password).matches()) {
            throw new ApiExceptions.BadRequestException(AuthDtos.CUSTOMER_PASSWORD_MESSAGE);
        }
    }

    private User requireActiveCustomer(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("User not found."));
        if (isPortalAccount(user)) {
            throw new ApiExceptions.ForbiddenOperationException("Portal accounts cannot use customer auth endpoints.");
        }
        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Account has been suspended.");
        }
        return user;
    }

    private static boolean isPortalAccount(User user) {
        return "ADMIN".equalsIgnoreCase(user.getRole()) || "MODERATOR".equalsIgnoreCase(user.getRole());
    }

    private static String generateSixDigitCode() {
        return String.format(Locale.US, "%06d", SECURE_RANDOM.nextInt(1_000_000));
    }

    private static boolean constantTimeEquals(String expected, String actual) {
        if (expected == null || actual == null) return false;
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8)
        );
    }

    private AuthDtos.AuthTokenResponse issueCustomerTokens(User user) {
        String sessionJti = java.util.UUID.randomUUID().toString();
        String access = jwtTokenProvider.generateAccessToken(
                user.getId(), user.getEmail(), user.getRole(), JwtTokenProvider.AUDIENCE_CUSTOMER, sessionJti
        );
        String refresh = jwtTokenProvider.generateRefreshToken(user.getId(), JwtTokenProvider.AUDIENCE_CUSTOMER);

        RefreshToken entity = new RefreshToken();
        entity.setUserId(user.getId());
        entity.setTokenHash(JwtTokenProvider.sha256Hex(refresh));
        entity.setSessionJti(sessionJti);
        entity.setExpiresAt(Instant.now().plusMillis(jwtTokenProvider.getRefreshExpirationMs()));
        entity.setRevoked(false);
        refreshTokenRepository.save(entity);

        boolean smsConfigured = phoneOtpSender.isConfigured();
        String phoneNote = user.isPhoneVerified()
                ? "Phone number verified."
                : smsConfigured
                ? "Phone verification pending via SMS OTP."
                : "Phone verification is currently unavailable because no SMS provider is configured (phoneVerified=false).";

        return new AuthDtos.AuthTokenResponse(access, refresh, "Bearer", toProfile(user), smsConfigured, phoneNote);
    }

    private AuthDtos.UserProfileResponse toProfile(User u) {
        return new AuthDtos.UserProfileResponse(
                u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole(),
                u.getStatus(), u.getCity(), u.isEmailVerified(), u.isPhoneVerified(), u.getCreatedAt()
        );
    }
}
