package com.outbroker.service;

import com.outbroker.common.ApiExceptions;
import com.outbroker.dto.AdminAuthDtos;
import com.outbroker.dto.AuthDtos;
import com.outbroker.entity.AdminActivityLog;
import com.outbroker.entity.RefreshToken;
import com.outbroker.entity.User;
import com.outbroker.repository.AdminActivityLogRepository;
import com.outbroker.repository.RefreshTokenRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.security.JwtTokenProvider;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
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
 * Enforces strict single-administrator provisioning (C1):
 * - Primary provisioning uses OUTBROKER_ADMIN_EMAIL & OUTBROKER_ADMIN_PASSWORD env vars.
 * - Public unauthenticated /setup is DISABLED by default and requires an explicit
 *   deployment-time OUTBROKER_ADMIN_SETUP_SECRET (>=24 chars) if ever enabled on a fresh DB.
 * - Issues ADMIN_WEB-scoped JWTs bound to revocable session JTIs so logout takes effect immediately.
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
    private final String envAdminEmail;
    private final String envAdminPassword;
    private final String envAdminName;
    private final String envAdminPhone;
    private final String setupSecret;

    public AdminAuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            AdminActivityLogRepository auditLogRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            @Value("${outbroker.admin.bootstrap-email:}") String envAdminEmail,
            @Value("${outbroker.admin.bootstrap-password:}") String envAdminPassword,
            @Value("${outbroker.admin.bootstrap-name:OUTBROKER Platform Admin}") String envAdminName,
            @Value("${outbroker.admin.bootstrap-phone:+910000000001}") String envAdminPhone,
            @Value("${outbroker.admin.setup-secret:}") String setupSecret
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditLogRepository = auditLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.envAdminEmail = envAdminEmail == null ? "" : envAdminEmail.trim();
        this.envAdminPassword = envAdminPassword == null ? "" : envAdminPassword;
        this.envAdminName = envAdminName == null || envAdminName.isBlank() ? "OUTBROKER Platform Admin" : envAdminName.trim();
        this.envAdminPhone = envAdminPhone == null || envAdminPhone.isBlank() ? "+910000000001" : envAdminPhone.trim();
        this.setupSecret = setupSecret == null ? "" : setupSecret.trim();
    }

    public boolean isEnvManagedAdminConfigured() {
        return !envAdminEmail.isBlank() && envAdminPassword.length() >= 8;
    }

    public boolean isSecretProtectedSetupEnabled() {
        return setupSecret.length() >= 24;
    }

    /**
     * Thread-safe, idempotent single-administrator bootstrap on startup.
     * Never creates a second ADMIN account if one already exists.
     */
    @Transactional
    public synchronized void ensureEnvAdminProvisioned() {
        if (!isEnvManagedAdminConfigured()) {
            if (!userRepository.existsByRoleIgnoreCase("ADMIN")) {
                log.warn("No OUTBROKER_ADMIN_EMAIL / OUTBROKER_ADMIN_PASSWORD configured and no ADMIN account exists yet.");
            }
            return;
        }
        String normalizedEmail = envAdminEmail.toLowerCase(Locale.ROOT);
        Optional<User> existingAdmin = userRepository.findFirstByRoleIgnoreCase("ADMIN");
        if (existingAdmin.isPresent()) {
            User admin = existingAdmin.get();
            if (!admin.getEmail().equalsIgnoreCase(normalizedEmail)) {
                log.warn("Single-admin lock active: an ADMIN account already exists; refusing to create a second ADMIN.");
                return;
            }
            admin.setFullName(envAdminName);
            admin.setPasswordHash(passwordEncoder.encode(envAdminPassword));
            admin.setStatus("ACTIVE");
            admin.setEmailVerified(true);
            admin.setPhoneVerified(true);
            User saved = userRepository.save(admin);
            logAdminAction(saved.getId(), "ADMIN_ENV_SYNC", "USER", saved.getId(),
                    "Synchronized designated single administrator credentials from environment.");
            return;
        }

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            log.error("Designated OUTBROKER_ADMIN_EMAIL is already registered as a non-admin account; refusing auto-promotion.");
            return;
        }

        User admin = new User();
        admin.setFullName(envAdminName);
        admin.setEmail(normalizedEmail);
        admin.setPhone(envAdminPhone);
        admin.setPasswordHash(passwordEncoder.encode(envAdminPassword));
        admin.setRole("ADMIN");
        admin.setStatus("ACTIVE");
        admin.setCity("Bengaluru");
        admin.setEmailVerified(true);
        admin.setPhoneVerified(true);
        User saved = userRepository.save(admin);
        logAdminAction(saved.getId(), "ADMIN_ENV_BOOTSTRAP", "USER", saved.getId(),
                "Initialized designated single administrator account from environment variables.");
    }

    @Transactional(readOnly = true)
    public AdminAuthDtos.SetupStatusResponse getSetupStatus() {
        boolean envManaged = isEnvManagedAdminConfigured();
        boolean adminExists = userRepository.existsByRoleIgnoreCase("ADMIN");
        // Public unauthenticated setup is NEVER enabled; only secret-protected setup is offered if explicitly configured
        boolean setupRequired = !envManaged && !adminExists && isSecretProtectedSetupEnabled();
        String note;
        if (adminExists || envManaged) {
            note = "Administrator portal is active. Sign in with your designated ADMIN account.";
        } else if (setupRequired) {
            note = "Protected one-time setup enabled. Provide the deployment setup secret to claim the sole administrator account.";
        } else {
            note = "Public setup is disabled. Configure OUTBROKER_ADMIN_EMAIL and OUTBROKER_ADMIN_PASSWORD in server environment variables.";
        }
        return new AdminAuthDtos.SetupStatusResponse(setupRequired, envManaged, note);
    }

    @Transactional
    public synchronized AdminAuthDtos.AdminSessionResponse claimInitialAdmin(
            AdminAuthDtos.InitialAdminSetupRequest req,
            String providedSetupSecret
    ) {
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
        if (isEnvManagedAdminConfigured() || userRepository.existsByRoleIgnoreCase("ADMIN")) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Initial administrator setup is permanently locked because a single administrator is already configured."
            );
        }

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
        admin.setRole("ADMIN");
        admin.setStatus("ACTIVE");
        admin.setCity("Bengaluru");
        admin.setEmailVerified(true);
        admin.setPhoneVerified(true);

        User saved = userRepository.save(admin);
        logAdminAction(saved.getId(), "ADMIN_SECRET_SETUP", "USER", saved.getId(),
                "Sole platform administrator initialized via secret-protected one-time setup.");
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
        // Check role before revealing password validity to prevent customer password oracle
        if (!"ADMIN".equalsIgnoreCase(account.getRole())) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Access denied: Only accounts with the ADMIN role can sign in to the Admin Dashboard."
            );
        }

        if (!passwordEncoder.matches(req.password(), account.getPasswordHash())) {
            logAdminAction(account.getId(), "ADMIN_LOGIN_FAILED", "ADMIN_SESSION", account.getId(),
                    "Failed administrator sign-in attempt (invalid password).");
            throw new ApiExceptions.UnauthorizedException(INVALID_ADMIN_CREDENTIALS_MSG);
        }

        if (!"ACTIVE".equalsIgnoreCase(account.getStatus())) {
            logAdminAction(account.getId(), "ADMIN_LOGIN_BLOCKED", "ADMIN_SESSION", account.getId(),
                    "Blocked sign-in attempt for inactive/suspended administrator account.");
            throw new ApiExceptions.ForbiddenOperationException("This administrator account is suspended.");
        }

        logAdminAction(account.getId(), "ADMIN_LOGIN", "ADMIN_SESSION", account.getId(),
                "Administrator authenticated on OUTBROKER Admin Web Dashboard.");
        return createAdminSession(account);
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
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Administrator account not found."));
        if (!"ADMIN".equalsIgnoreCase(admin.getRole()) || !"ACTIVE".equalsIgnoreCase(admin.getStatus())) {
            existing.setRevoked(true);
            refreshTokenRepository.save(existing);
            throw new ApiExceptions.ForbiddenOperationException("Administrator access has been revoked.");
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
                "Administrator signed out and session tokens (access & refresh) were revoked immediately.");
    }

    @Transactional(readOnly = true)
    public AdminAuthDtos.AdminProfile getAuthenticatedAdmin(Long adminUserId) {
        User admin = userRepository.findById(adminUserId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Administrator account not found."));
        if (!"ADMIN".equalsIgnoreCase(admin.getRole()) || !"ACTIVE".equalsIgnoreCase(admin.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Administrator privileges required.");
        }
        return toAdminProfile(admin);
    }

    private AdminAuthDtos.AdminSessionResponse createAdminSession(User admin) {
        String sessionJti = UUID.randomUUID().toString();
        String access = jwtTokenProvider.generateAccessToken(
                admin.getId(), admin.getEmail(), "ADMIN", JwtTokenProvider.AUDIENCE_ADMIN, sessionJti
        );
        String refresh = jwtTokenProvider.generateRefreshToken(
                admin.getId(), JwtTokenProvider.AUDIENCE_ADMIN, sessionJti
        );

        RefreshToken entity = new RefreshToken();
        entity.setUserId(admin.getId());
        entity.setTokenHash(JwtTokenProvider.sha256Hex(refresh));
        entity.setSessionJti(sessionJti);
        entity.setExpiresAt(Instant.now().plusMillis(jwtTokenProvider.getRefreshExpirationMs()));
        entity.setRevoked(false);
        refreshTokenRepository.save(entity);

        return new AdminAuthDtos.AdminSessionResponse(
                access, refresh, "Bearer", JwtTokenProvider.AUDIENCE_ADMIN, toAdminProfile(admin)
        );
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
        return new AdminAuthDtos.AdminProfile(
                u.getId(), u.getFullName(), u.getEmail(), u.getPhone(),
                u.getRole(), u.getStatus(), u.getCity(), u.getCreatedAt()
        );
    }
}
