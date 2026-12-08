package com.outbroker.service;

import com.outbroker.common.ApiExceptions;
import com.outbroker.dto.AdminAuthDtos;
import com.outbroker.dto.AuthDtos;
import com.outbroker.entity.AdminActivityLog;
import com.outbroker.entity.RefreshToken;
import com.outbroker.entity.User;
import com.outbroker.entity.UserRole;
import com.outbroker.repository.AdminActivityLogRepository;
import com.outbroker.repository.RefreshTokenRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.security.JwtTokenProvider;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Dedicated authentication service for the standalone OUTBROKER Admin Web Dashboard.
 * Enforces strict single-administrator provisioning & security:
 * - Primary provisioning uses OUTBROKER_ADMIN_EMAIL & OUTBROKER_ADMIN_PASSWORD env vars.
 * - Never overwrites an existing administrator's password on normal restart.
 * - Fails safely on email conflict (never silently promotes a customer account to ADMIN).
 * - Controlled out-of-band recovery requires explicit OUTBROKER_ADMIN_PASSWORD_RESET=true.
 * - POST /api/v1/admin/auth/setup ALWAYS returns 403 in prod and is disabled by default in dev.
 * - Issues ADMIN_WEB-scoped JWTs bound to revocable session JTIs so logout/password change revokes immediately.
 */
@Service
public class AdminAuthService {

    private static final Logger log = LoggerFactory.getLogger(AdminAuthService.class);
    private static final String INVALID_ADMIN_CREDENTIALS_MSG = "Invalid administrator credentials.";

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AdminActivityLogRepository auditLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final Environment environment;
    private final String envAdminEmail;
    private final String envAdminPassword;
    private final String envAdminName;
    private final String envAdminPhone;
    private final String setupSecret;
    private final boolean allowPasswordReset;
    private final ModeratorPermissionService moderatorPermissionService;

    public AdminAuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            AdminActivityLogRepository auditLogRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            Environment environment,
            String envAdminEmail,
            String envAdminPassword,
            String envAdminName,
            String envAdminPhone,
            String setupSecret,
            boolean allowPasswordReset
    ) {
        this(
                userRepository, refreshTokenRepository, auditLogRepository,
                passwordEncoder, jwtTokenProvider, environment,
                envAdminEmail, envAdminPassword, envAdminName, envAdminPhone,
                setupSecret, allowPasswordReset, null
        );
    }

    @Autowired
    public AdminAuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            AdminActivityLogRepository auditLogRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            Environment environment,
            @Value("${outbroker.admin.bootstrap-email:}") String envAdminEmail,
            @Value("${outbroker.admin.bootstrap-password:}") String envAdminPassword,
            @Value("${outbroker.admin.bootstrap-name:OUTBROKER Platform Admin}") String envAdminName,
            @Value("${outbroker.admin.bootstrap-phone:+910000000001}") String envAdminPhone,
            @Value("${outbroker.admin.setup-secret:}") String setupSecret,
            @Value("${outbroker.admin.password-reset:false}") boolean allowPasswordReset,
            ModeratorPermissionService moderatorPermissionService
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditLogRepository = auditLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.environment = environment;
        this.envAdminEmail = envAdminEmail == null ? "" : envAdminEmail.trim();
        this.envAdminPassword = envAdminPassword == null ? "" : envAdminPassword;
        this.envAdminName = envAdminName == null || envAdminName.isBlank() ? "OUTBROKER Platform Admin" : envAdminName.trim();
        this.envAdminPhone = envAdminPhone == null || envAdminPhone.isBlank() ? "+910000000001" : envAdminPhone.trim();
        this.setupSecret = setupSecret == null ? "" : setupSecret.trim();
        this.allowPasswordReset = allowPasswordReset;
        this.moderatorPermissionService = moderatorPermissionService;
    }

    public boolean isProdProfile() {
        return environment != null && environment.acceptsProfiles(Profiles.of("prod"));
    }

    public boolean isEnvManagedAdminConfigured() {
        return !envAdminEmail.isBlank() && envAdminPassword.length() >= 8;
    }

    public boolean isSecretProtectedSetupEnabled() {
        return !isProdProfile() && setupSecret.length() >= 24;
    }

    /**
     * Thread-safe, idempotent single-administrator bootstrap on startup.
     * - Never overwrites an existing administrator's password on routine restarts.
     * - Never silently promotes an existing customer account (fails safely with configuration conflict).
     * - Never creates a second ADMIN account.
     * - Supports explicit controlled recovery only when OUTBROKER_ADMIN_PASSWORD_RESET=true.
     */
    @Transactional
    public synchronized void ensureEnvAdminProvisioned() {
        if (!isEnvManagedAdminConfigured()) {
            if (!userRepository.existsByRoleIgnoreCase(UserRole.ADMIN.name())) {
                log.warn("No OUTBROKER_ADMIN_EMAIL / OUTBROKER_ADMIN_PASSWORD configured and no ADMIN account exists yet.");
            }
            return;
        }

        String normalizedEmail = envAdminEmail.toLowerCase(Locale.ROOT);
        Optional<User> existingAdmin = userRepository.findFirstByRoleIgnoreCase(UserRole.ADMIN.name());
        if (existingAdmin.isPresent()) {
            User admin = existingAdmin.get();
            if (!admin.getEmail().equalsIgnoreCase(normalizedEmail)) {
                throw new IllegalStateException(
                        "Single-administrator configuration conflict: an ADMIN account already exists with a different email. "
                                + "Refusing to create a second administrator."
                );
            }
            if (allowPasswordReset) {
                validateAdminPasswordStrength(envAdminPassword);
                admin.setPasswordHash(passwordEncoder.encode(envAdminPassword));
                admin.setMustChangePassword(true);
                admin.setStatus("ACTIVE");
                User saved = userRepository.save(admin);
                refreshTokenRepository.revokeAllActiveForUser(saved.getId());
                logAdminAction(saved.getId(), "ADMIN_PASSWORD_RECOVERY", "USER", saved.getId(),
                        "Controlled out-of-band administrator password recovery executed; all prior sessions revoked.");
                log.warn("Controlled OUTBROKER_ADMIN_PASSWORD_RESET executed. Remove OUTBROKER_ADMIN_PASSWORD_RESET immediately.");
            } else {
                log.info("Existing sole administrator account detected; preserving current hashed password without overwrite.");
            }
            return;
        }

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new IllegalStateException(
                    "Administrator provisioning conflict: OUTBROKER_ADMIN_EMAIL is already registered to a non-admin account. "
                            + "Refusing to silently promote a customer account to ADMIN."
            );
        }

        User admin = new User();
        admin.setFullName(envAdminName);
        admin.setEmail(normalizedEmail);
        admin.setPhone(envAdminPhone);
        admin.setPasswordHash(passwordEncoder.encode(envAdminPassword));
        admin.setRole(UserRole.ADMIN.name());
        admin.setStatus("ACTIVE");
        admin.setCity("Bengaluru");
        admin.setEmailVerified(true);
        admin.setPhoneVerified(true);
        admin.setMustChangePassword(true);
        User saved = userRepository.save(admin);
        logAdminAction(saved.getId(), "ADMIN_ENV_BOOTSTRAP", "USER", saved.getId(),
                "Initialized sole designated administrator account from server environment variables (initial password rotation required).");
    }

    @Transactional(readOnly = true)
    public AdminAuthDtos.SetupStatusResponse getSetupStatus() {
        boolean envManaged = isEnvManagedAdminConfigured();
        boolean adminExists = userRepository.existsByRoleIgnoreCase(UserRole.ADMIN.name());
        boolean setupRequired = !isProdProfile() && !envManaged && !adminExists && isSecretProtectedSetupEnabled();
        String note;
        if (adminExists || envManaged) {
            note = "Administrator portal is active. Sign in with your designated ADMIN account.";
        } else if (setupRequired) {
            note = "Development-only protected one-time setup enabled. Provide the deployment setup secret to claim the sole administrator account.";
        } else {
            note = "Administrator setup endpoint is disabled. Provision the designated admin via OUTBROKER_ADMIN_EMAIL and OUTBROKER_ADMIN_PASSWORD.";
        }
        return new AdminAuthDtos.SetupStatusResponse(setupRequired, envManaged, note);
    }

    @Transactional
    public synchronized AdminAuthDtos.AdminSessionResponse claimInitialAdmin(
            AdminAuthDtos.InitialAdminSetupRequest req,
            String providedSetupSecret
    ) {
        if (isProdProfile()) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Administrator setup endpoint is permanently disabled in production."
            );
        }
        if (!isSecretProtectedSetupEnabled()) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Public administrator setup is disabled. Provision the designated admin via OUTBROKER_ADMIN_EMAIL and OUTBROKER_ADMIN_PASSWORD."
            );
        }
        if (providedSetupSecret == null || !constantTimeEquals(setupSecret, providedSetupSecret.trim())) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Invalid or missing X-Admin-Setup-Secret header."
            );
        }
        if (isEnvManagedAdminConfigured() || userRepository.existsByRoleIgnoreCase(UserRole.ADMIN.name())) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Initial administrator setup is permanently locked because a single administrator is already configured."
            );
        }

        validateAdminPasswordStrength(req.password());

        String cleanEmail = req.email().trim().toLowerCase(Locale.ROOT);
        String cleanPhone = req.phone().trim();
        if (userRepository.existsByEmailIgnoreCase(cleanEmail)) {
            throw new ApiExceptions.ConflictException("Email address is already in use.");
        }
        if (userRepository.existsByPhone(cleanPhone)) {
            throw new ApiExceptions.ConflictException("Phone number is already in use.");
        }

        User admin = new User();
        admin.setFullName(req.fullName().trim());
        admin.setEmail(cleanEmail);
        admin.setPhone(cleanPhone);
        admin.setPasswordHash(passwordEncoder.encode(req.password()));
        admin.setRole(UserRole.ADMIN.name());
        admin.setStatus("ACTIVE");
        admin.setCity("Bengaluru");
        admin.setEmailVerified(true);
        admin.setPhoneVerified(true);
        admin.setMustChangePassword(false);

        User saved = userRepository.save(admin);
        logAdminAction(saved.getId(), "ADMIN_SECRET_SETUP", "USER", saved.getId(),
                "Sole platform administrator initialized via development secret-protected setup.");
        return createAdminSession(saved);
    }

    @Transactional
    public AdminAuthDtos.AdminSessionResponse loginAdmin(AuthDtos.LoginRequest req, String cfVerifiedEmail) {
        String cleanEmail = req.email().trim().toLowerCase(Locale.ROOT);

        if (cfVerifiedEmail != null && !cfVerifiedEmail.isBlank()
                && !cfVerifiedEmail.equalsIgnoreCase(cleanEmail)) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Signed-in Cloudflare Access identity does not match the requested administrator account."
            );
        }

        Optional<User> optAccount = userRepository.findByEmailIgnoreCase(cleanEmail);
        if (optAccount.isEmpty()) {
            throw new ApiExceptions.UnauthorizedException(INVALID_ADMIN_CREDENTIALS_MSG);
        }

        User account = optAccount.get();
        if (!isPortalRole(account.getRole())) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Access denied: Only designated ADMIN or authorized MODERATOR accounts can sign in to the Admin Portal."
            );
        }

        if (!passwordEncoder.matches(req.password(), account.getPasswordHash())) {
            logAdminAction(account.getId(), "ADMIN_LOGIN_FAILED", "ADMIN_SESSION", account.getId(),
                    "Failed portal sign-in attempt (invalid password) for role=" + account.getRole() + ".");
            throw new ApiExceptions.UnauthorizedException(INVALID_ADMIN_CREDENTIALS_MSG);
        }

        if (!"ACTIVE".equalsIgnoreCase(account.getStatus())) {
            logAdminAction(account.getId(), "ADMIN_LOGIN_BLOCKED", "ADMIN_SESSION", account.getId(),
                    "Blocked sign-in attempt for inactive/suspended " + account.getRole() + " account.");
            throw new ApiExceptions.ForbiddenOperationException("This portal account is suspended.");
        }

        String loginAction = UserRole.MODERATOR.name().equalsIgnoreCase(account.getRole())
                ? "MODERATOR_LOGIN"
                : "ADMIN_LOGIN";
        logAdminAction(account.getId(), loginAction, "ADMIN_SESSION", account.getId(),
                account.getRole() + " authenticated on OUTBROKER Admin Web Dashboard.");
        return createAdminSession(account);
    }

    @Transactional
    public AdminAuthDtos.AdminSessionResponse changeAdminPassword(
            Long adminUserId,
            AdminAuthDtos.ChangePasswordRequest req
    ) {
        User admin = userRepository.findById(adminUserId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Portal account not found."));
        if (!isPortalRole(admin.getRole()) || !"ACTIVE".equalsIgnoreCase(admin.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Active portal privileges required.");
        }
        if (!passwordEncoder.matches(req.currentPassword(), admin.getPasswordHash())) {
            logAdminAction(admin.getId(), "ADMIN_PASSWORD_CHANGE_FAILED", "ADMIN_SESSION", admin.getId(),
                    "Failed administrator password rotation attempt (invalid current password).");
            throw new ApiExceptions.UnauthorizedException("Current administrator password is incorrect.");
        }
        if (passwordEncoder.matches(req.newPassword(), admin.getPasswordHash())) {
            throw new ApiExceptions.BadRequestException("New password must be different from the current password.");
        }
        validateAdminPasswordStrength(req.newPassword());

        admin.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        admin.setMustChangePassword(false);
        User saved = userRepository.save(admin);

        // Immediately revoke all prior sessions on password rotation
        refreshTokenRepository.revokeAllActiveForUser(saved.getId());
        logAdminAction(saved.getId(), "ADMIN_PASSWORD_CHANGED", "USER", saved.getId(),
                "Administrator rotated account password and revoked all previous sessions.");

        return createAdminSession(saved);
    }

    @Transactional
    public AdminAuthDtos.AdminSessionResponse refreshAdminSession(AuthDtos.RefreshTokenRequest req) {
        String rawToken = req.refreshToken().trim();
        Claims claims;
        try {
            claims = jwtTokenProvider.parseAndValidate(rawToken);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new ApiExceptions.UnauthorizedException("Admin refresh token is invalid or expired.");
        }
        if (!"REFRESH".equals(claims.get("type", String.class))
                || !JwtTokenProvider.AUDIENCE_ADMIN.equals(claims.get("aud", String.class))) {
            throw new ApiExceptions.ForbiddenOperationException("Token is not valid for the Admin Dashboard.");
        }

        String hash = JwtTokenProvider.sha256Hex(rawToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHashAndRevokedFalse(hash)
                .orElseThrow(() -> new ApiExceptions.UnauthorizedException("Refresh token has been revoked."));
        if (existing.getExpiresAt().isBefore(Instant.now())) {
            existing.setRevoked(true);
            refreshTokenRepository.save(existing);
            throw new ApiExceptions.UnauthorizedException("Admin session expired. Please sign in again.");
        }

        User admin = userRepository.findById(existing.getUserId())
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Portal account not found."));
        if (!isPortalRole(admin.getRole()) || !"ACTIVE".equalsIgnoreCase(admin.getStatus())) {
            existing.setRevoked(true);
            refreshTokenRepository.save(existing);
            throw new ApiExceptions.ForbiddenOperationException("Portal access has been revoked.");
        }

        existing.setRevoked(true);
        refreshTokenRepository.save(existing);
        return createAdminSession(admin);
    }

    @Transactional
    public void logoutAdmin(Long adminUserId, String optionalRefreshToken) {
        if (optionalRefreshToken != null && !optionalRefreshToken.isBlank()) {
            String hash = JwtTokenProvider.sha256Hex(optionalRefreshToken.trim());
            refreshTokenRepository.findByTokenHashAndRevokedFalse(hash).ifPresent(stored -> {
                if (stored.getUserId().equals(adminUserId)) {
                    stored.setRevoked(true);
                    refreshTokenRepository.save(stored);
                }
            });
        } else {
            refreshTokenRepository.revokeAllActiveForUser(adminUserId);
        }
        logAdminAction(adminUserId, "ADMIN_LOGOUT", "ADMIN_SESSION", adminUserId,
                "Portal account signed out and session tokens (access & refresh) were revoked immediately.");
    }

    @Transactional(readOnly = true)
    public AdminAuthDtos.AdminProfile getAuthenticatedAdmin(Long adminUserId) {
        User admin = userRepository.findById(adminUserId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Portal account not found."));
        if (!isPortalRole(admin.getRole()) || !"ACTIVE".equalsIgnoreCase(admin.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Active portal privileges required.");
        }
        return toAdminProfile(admin);
    }

    private void validateAdminPasswordStrength(String password) {
        if (password == null || password.length() < 12) {
            throw new ApiExceptions.BadRequestException(
                    "Administrator password must be at least 12 characters long."
            );
        }
        boolean hasUpper = password.chars().anyMatch(Character::isUpperCase);
        boolean hasLower = password.chars().anyMatch(Character::isLowerCase);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        boolean hasSpecial = password.chars().anyMatch(ch -> !Character.isLetterOrDigit(ch));
        if (!hasUpper || !hasLower || !hasDigit || !hasSpecial) {
            throw new ApiExceptions.BadRequestException(
                    "Administrator password must include uppercase, lowercase, a digit, and a special character."
            );
        }
    }

    private AdminAuthDtos.AdminSessionResponse createAdminSession(User account) {
        String authoritativeRole = account.getRole().trim().toUpperCase(Locale.ROOT);
        String sessionJti = UUID.randomUUID().toString();
        // Critical security invariant: sign the account's actual DB role (never hardcode ADMIN)
        String access = jwtTokenProvider.generateAccessToken(
                account.getId(), account.getEmail(), authoritativeRole, JwtTokenProvider.AUDIENCE_ADMIN, sessionJti
        );
        String refresh = jwtTokenProvider.generateRefreshToken(
                account.getId(), JwtTokenProvider.AUDIENCE_ADMIN, sessionJti
        );

        RefreshToken entity = new RefreshToken();
        entity.setUserId(account.getId());
        entity.setTokenHash(JwtTokenProvider.sha256Hex(refresh));
        entity.setSessionJti(sessionJti);
        entity.setExpiresAt(Instant.now().plusMillis(jwtTokenProvider.getRefreshExpirationMs()));
        entity.setRevoked(false);
        refreshTokenRepository.save(entity);

        return new AdminAuthDtos.AdminSessionResponse(
                access, refresh, "Bearer", JwtTokenProvider.AUDIENCE_ADMIN, toAdminProfile(account)
        );
    }

    private static boolean isPortalRole(String role) {
        return UserRole.parse(role).map(UserRole::isAdminPortalRole).orElse(false);
    }

    private void logAdminAction(Long adminId, String action, String targetType, Long targetId, String summary) {
        AdminActivityLog entry = new AdminActivityLog();
        entry.setAdminId(adminId);
        entry.setActionType(action);
        entry.setTargetType(targetType);
        entry.setTargetId(targetId);
        entry.setSummary(summary);
        auditLogRepository.save(entry);
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }

    private AdminAuthDtos.AdminProfile toAdminProfile(User u) {
        java.util.List<com.outbroker.dto.ModeratorPermissionDtos.EffectiveModulePermissionDto> effectivePermissions =
                (UserRole.MODERATOR.name().equalsIgnoreCase(u.getRole()) && moderatorPermissionService != null)
                        ? moderatorPermissionService.getEffectivePermissions(u.getId())
                        : java.util.List.of();
        return new AdminAuthDtos.AdminProfile(
                u.getId(), u.getFullName(), u.getEmail(), u.getPhone(),
                u.getRole(), u.getStatus(), u.getCity(), u.isMustChangePassword(), u.getCreatedAt(),
                u.getPermissionVersion(), effectivePermissions
        );
    }
}
