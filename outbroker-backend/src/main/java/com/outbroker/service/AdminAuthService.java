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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;

/**
 * Dedicated authentication service for the standalone OUTBROKER Admin Web Dashboard.
 * Completely separated from customer login; issues ADMIN_WEB-scoped JWT tokens only.
 */
@Service
public class AdminAuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AdminActivityLogRepository auditLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final String envAdminEmail;
    private final String envAdminPassword;
    private final String envAdminName;
    private final String envAdminPhone;

    public AdminAuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            AdminActivityLogRepository auditLogRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            @Value("${outbroker.admin.bootstrap-email:}") String envAdminEmail,
            @Value("${outbroker.admin.bootstrap-password:}") String envAdminPassword,
            @Value("${outbroker.admin.bootstrap-name:OUTBROKER Platform Admin}") String envAdminName,
            @Value("${outbroker.admin.bootstrap-phone:+910000000001}") String envAdminPhone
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
    }

    public boolean isEnvManagedAdminConfigured() {
        return !envAdminEmail.isBlank() && envAdminPassword.length() >= 8;
    }

    @Transactional
    public void ensureEnvAdminProvisioned() {
        if (!isEnvManagedAdminConfigured()) {
            return;
        }
        String normalizedEmail = envAdminEmail.toLowerCase(Locale.ROOT);
        User admin = userRepository.findByEmailIgnoreCase(normalizedEmail).orElseGet(User::new);
        admin.setFullName(envAdminName);
        admin.setEmail(normalizedEmail);
        admin.setPhone(admin.getPhone() != null ? admin.getPhone() : envAdminPhone);
        admin.setPasswordHash(passwordEncoder.encode(envAdminPassword));
        admin.setRole("ADMIN");
        admin.setStatus("ACTIVE");
        admin.setCity(admin.getCity() != null ? admin.getCity() : "Bengaluru");
        admin.setEmailVerified(true);
        admin.setPhoneVerified(true);
        User saved = userRepository.save(admin);
        logAdminAction(saved.getId(), "ADMIN_ENV_SYNC", "USER", saved.getId(),
                "Synchronized environment-managed administrator credentials.");
    }

    @Transactional(readOnly = true)
    public AdminAuthDtos.SetupStatusResponse getSetupStatus() {
        boolean envManaged = isEnvManagedAdminConfigured();
        boolean adminExists = userRepository.existsByRoleIgnoreCase("ADMIN");
        boolean setupRequired = !envManaged && !adminExists;
        String note = setupRequired
                ? "No administrator exists yet. Complete one-time initial Admin setup."
                : (envManaged
                    ? "Administrator credentials are managed via server environment variables."
                    : "Administrator portal is active. Sign in with your ADMIN account.");
        return new AdminAuthDtos.SetupStatusResponse(setupRequired, envManaged, note);
    }

    @Transactional
    public AdminAuthDtos.AdminSessionResponse claimInitialAdmin(AdminAuthDtos.InitialAdminSetupRequest req) {
        if (isEnvManagedAdminConfigured() || userRepository.existsByRoleIgnoreCase("ADMIN")) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Initial administrator setup is locked because an administrator is already configured."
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
        logAdminAction(saved.getId(), "ADMIN_FIRST_RUN_SETUP", "USER", saved.getId(),
                "Initial platform administrator claimed via one-time setup.");
        return createAdminSession(saved);
    }

    @Transactional
    public AdminAuthDtos.AdminSessionResponse loginAdmin(AuthDtos.LoginRequest req) {
        String cleanEmail = req.email().trim().toLowerCase(Locale.ROOT);
        User account = userRepository.findByEmailIgnoreCase(cleanEmail)
                .orElseThrow(() -> new ApiExceptions.BadRequestException("Invalid administrator email or password."));

        if (!passwordEncoder.matches(req.password(), account.getPasswordHash())) {
            throw new ApiExceptions.BadRequestException("Invalid administrator email or password.");
        }
        if (!"ADMIN".equalsIgnoreCase(account.getRole())) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Access denied: Only accounts with the ADMIN role can sign in to the Admin Dashboard."
            );
        }
        if (!"ACTIVE".equalsIgnoreCase(account.getStatus())) {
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
            throw new ApiExceptions.ForbiddenOperationException("Admin refresh token is invalid or expired.");
        }
        if (!"REFRESH".equals(claims.get("type", String.class))
                || !JwtTokenProvider.AUDIENCE_ADMIN.equals(claims.get("aud", String.class))) {
            throw new ApiExceptions.ForbiddenOperationException("Token is not valid for the Admin Dashboard.");
        }

        String hash = JwtTokenProvider.sha256Hex(rawToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHashAndRevokedFalse(hash)
                .orElseThrow(() -> new ApiExceptions.ForbiddenOperationException("Refresh token has been revoked."));
        if (existing.getExpiresAt().isBefore(Instant.now())) {
            existing.setRevoked(true);
            refreshTokenRepository.save(existing);
            throw new ApiExceptions.ForbiddenOperationException("Admin session expired. Please sign in again.");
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
                "Administrator signed out and session tokens were revoked.");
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
        String access = jwtTokenProvider.generateAccessToken(
                admin.getId(), admin.getEmail(), "ADMIN", JwtTokenProvider.AUDIENCE_ADMIN
        );
        String refresh = jwtTokenProvider.generateRefreshToken(admin.getId(), JwtTokenProvider.AUDIENCE_ADMIN);

        RefreshToken entity = new RefreshToken();
        entity.setUserId(admin.getId());
        entity.setTokenHash(JwtTokenProvider.sha256Hex(refresh));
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

    private AdminAuthDtos.AdminProfile toAdminProfile(User u) {
        return new AdminAuthDtos.AdminProfile(
                u.getId(), u.getFullName(), u.getEmail(), u.getPhone(),
                u.getRole(), u.getStatus(), u.getCity(), u.getCreatedAt()
        );
    }
}
