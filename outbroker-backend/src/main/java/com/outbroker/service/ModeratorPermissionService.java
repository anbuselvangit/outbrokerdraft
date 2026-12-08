package com.outbroker.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.outbroker.common.ApiExceptions;
import com.outbroker.dto.ModeratorPermissionDtos;
import com.outbroker.entity.AdminActivityLog;
import com.outbroker.entity.ModeratorModulePermission;
import com.outbroker.entity.ModeratorPermissionAuditLog;
import com.outbroker.entity.ModeratorPermissionRequest;
import com.outbroker.entity.PermissionModule;
import com.outbroker.entity.User;
import com.outbroker.entity.UserRole;
import com.outbroker.repository.AdminActivityLogRepository;
import com.outbroker.repository.ModeratorModulePermissionRepository;
import com.outbroker.repository.ModeratorPermissionAuditLogRepository;
import com.outbroker.repository.ModeratorPermissionRequestRepository;
import com.outbroker.repository.PermissionModuleRepository;
import com.outbroker.repository.RefreshTokenRepository;
import com.outbroker.repository.UserRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Authoritative database-driven Dynamic Moderator RBAC & Permission Request Service.
 *
 * Security guarantees:
 *  - Every permission check reads live database state (never trusting JWT claims or frontend state).
 *  - Each operation flag (READ, WRITE, CREATE, EDIT, MODIFY, DELETE) is strictly independent;
 *    WRITE never implies CREATE, EDIT, MODIFY, or DELETE.
 *  - ADMIN-only modules (USER_MANAGEMENT, MODERATOR_MANAGEMENT, SYSTEM_SETTINGS) and all
 *    APPROVE/REJECT actions can NEVER be granted to a MODERATOR.
 *  - Expiry is enforced synchronously on every authorization check as well as via periodic sweep.
 *  - Every lifecycle, grant, request, decision, revocation, and expiry event is written to the
 *    strictly append-only moderator_permission_audit_logs table.
 */
@Service
public class ModeratorPermissionService {

    public static final Set<String> VALID_OPERATIONS = Set.of(
            "READ", "WRITE", "CREATE", "EDIT", "MODIFY", "DELETE"
    );

    public static final Set<String> ADMIN_ONLY_MODULES = Set.of(
            "USER_MANAGEMENT", "MODERATOR_MANAGEMENT", "SYSTEM_SETTINGS"
    );

    private final UserRepository userRepository;
    private final PermissionModuleRepository moduleRepository;
    private final ModeratorModulePermissionRepository permissionRepository;
    private final ModeratorPermissionRequestRepository requestRepository;
    private final ModeratorPermissionAuditLogRepository permAuditRepository;
    private final AdminActivityLogRepository adminAuditRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;

    public ModeratorPermissionService(
            UserRepository userRepository,
            PermissionModuleRepository moduleRepository,
            ModeratorModulePermissionRepository permissionRepository,
            ModeratorPermissionRequestRepository requestRepository,
            ModeratorPermissionAuditLogRepository permAuditRepository,
            AdminActivityLogRepository adminAuditRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            ObjectMapper objectMapper
    ) {
        this.userRepository = userRepository;
        this.moduleRepository = moduleRepository;
        this.permissionRepository = permissionRepository;
        this.requestRepository = requestRepository;
        this.permAuditRepository = permAuditRepository;
        this.adminAuditRepository = adminAuditRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.objectMapper = objectMapper;
    }

    // ── Live Authorization Evaluation (Read-Only / Fail-Closed) ──────────────

    @Transactional(readOnly = true)
    public boolean hasPermission(Long moderatorUserId, String moduleKey, String operation) {
        if (moderatorUserId == null || moduleKey == null || operation == null) {
            return false;
        }
        String cleanModule = moduleKey.trim().toUpperCase(Locale.ROOT);
        String cleanOp = operation.trim().toUpperCase(Locale.ROOT);

        // Hard non-overridable boundaries: never allow admin-only modules or approve/reject
        if (ADMIN_ONLY_MODULES.contains(cleanModule) || !VALID_OPERATIONS.contains(cleanOp)) {
            return false;
        }

        Optional<User> optUser = userRepository.findById(moderatorUserId);
        if (optUser.isEmpty()) {
            return false;
        }
        User user = optUser.get();
        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())
                || !UserRole.MODERATOR.name().equalsIgnoreCase(user.getRole())) {
            return false;
        }

        Optional<PermissionModule> optModule = moduleRepository.findById(cleanModule);
        if (optModule.isEmpty()
                || !optModule.get().isAllowModeratorGrant()
                || !optModule.get().supportsOperation(cleanOp)) {
            return false;
        }

        Optional<ModeratorModulePermission> optPerm =
                permissionRepository.findByModeratorUserIdAndModuleKey(moderatorUserId, cleanModule);
        if (optPerm.isEmpty()) {
            return false;
        }
        ModeratorModulePermission perm = optPerm.get();
        if (!perm.isActive() || perm.isExpiredAt(Instant.now())) {
            return false;
        }
        return perm.hasExactOperation(cleanOp);
    }

    @Transactional(readOnly = true)
    public List<ModeratorPermissionDtos.EffectiveModulePermissionDto> getEffectivePermissions(Long moderatorUserId) {
        Instant now = Instant.now();
        Map<String, PermissionModule> modules = loadModuleMap();
        return permissionRepository.findByModeratorUserIdAndActiveTrueOrderByModuleKeyAsc(moderatorUserId)
                .stream()
                .filter(p -> !p.isExpiredAt(now))
                .filter(p -> {
                    PermissionModule m = modules.get(p.getModuleKey());
                    return m != null && m.isAllowModeratorGrant() && p.hasAnyFlagEnabled();
                })
                .map(p -> toEffectiveDto(p, modules))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ModeratorPermissionDtos.PermissionModuleDto> listModules() {
        return moduleRepository.findAllByOrderByAllowModeratorGrantDescModuleKeyAsc()
                .stream()
                .map(m -> new ModeratorPermissionDtos.PermissionModuleDto(
                        m.getModuleKey(),
                        m.getDisplayName(),
                        m.getDescription(),
                        m.isSupportsRead(),
                        m.isSupportsWrite(),
                        m.isSupportsCreate(),
                        m.isSupportsEdit(),
                        m.isSupportsModify(),
                        m.isSupportsDelete(),
                        m.isAllowModeratorGrant()
                ))
                .toList();
    }

    // ── ADMIN-Exclusive Moderator Provisioning & Management ──────────────────

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public List<ModeratorPermissionDtos.ModeratorSummaryDto> listModerators() {
        List<User> moderators = userRepository.findAllByRoleIgnoreCase(UserRole.MODERATOR.name());
        return moderators.stream()
                .map(m -> toModeratorSummary(m, getEffectivePermissions(m.getId())))
                .toList();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public ModeratorPermissionDtos.ModeratorDetailDto getModeratorDetail(Long moderatorId) {
        User moderator = requireModeratorAccount(moderatorId);
        List<ModeratorPermissionDtos.EffectiveModulePermissionDto> perms = getEffectivePermissions(moderator.getId());
        List<ModeratorPermissionDtos.PermissionRequestDto> requests =
                requestRepository.findByModeratorUserIdOrderByCreatedAtDesc(moderator.getId())
                        .stream()
                        .map(this::toRequestDto)
                        .toList();
        List<ModeratorPermissionDtos.PermissionAuditEntryDto> audit =
                permAuditRepository.findByModeratorUserIdOrderByCreatedAtDesc(moderator.getId())
                        .stream()
                        .map(this::toAuditDto)
                        .toList();
        return new ModeratorPermissionDtos.ModeratorDetailDto(
                toModeratorSummary(moderator, perms),
                requests,
                audit
        );
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ModeratorPermissionDtos.ModeratorSummaryDto createModerator(
            Long adminId,
            ModeratorPermissionDtos.CreateModeratorRequest req
    ) {
        User admin = requireActiveAdmin(adminId);
        validateStrongPassword(req.password());

        String cleanEmail = req.email().trim().toLowerCase(Locale.ROOT);
        String cleanPhone = req.phone().trim();
        if (userRepository.existsByEmailIgnoreCase(cleanEmail)) {
            throw new ApiExceptions.ConflictException("Email address is already in use.");
        }
        if (userRepository.existsByPhone(cleanPhone)) {
            throw new ApiExceptions.ConflictException("Phone number is already in use.");
        }

        User moderator = new User();
        moderator.setFullName(req.fullName().trim());
        moderator.setEmail(cleanEmail);
        moderator.setPhone(cleanPhone);
        moderator.setPasswordHash(passwordEncoder.encode(req.password()));
        moderator.setRole(UserRole.MODERATOR.name());
        moderator.setStatus("ACTIVE");
        moderator.setCity(req.city() == null || req.city().isBlank() ? "Bengaluru" : req.city().trim());
        moderator.setEmailVerified(true);
        moderator.setPhoneVerified(true);
        moderator.setMustChangePassword(true);
        moderator.setPermissionVersion(1L);

        User saved = userRepository.saveAndFlush(moderator);
        String creationReason = (req.reason() != null && !req.reason().isBlank())
                ? req.reason().trim()
                : "Moderator account created and authorized by Administrator.";

        recordPermissionAudit(
                admin.getId(), admin.getRole(), saved.getId(), null,
                "MODERATOR_CREATED", null, null, null,
                toJson(Map.of("role", "MODERATOR", "status", "ACTIVE")),
                creationReason
        );
        logAdminAction(admin.getId(), "MODERATOR_CREATED", "USER", saved.getId(),
                "Created MODERATOR account " + saved.getEmail());

        // Assign initial modules strictly as READ-ONLY (WRITE/CREATE/EDIT/MODIFY/DELETE = OFF)
        if (req.initialReadOnlyModules() != null) {
            for (String rawKey : req.initialReadOnlyModules()) {
                if (rawKey != null && !rawKey.isBlank()) {
                    assignModuleReadOnlyInternal(admin, saved, rawKey, null,
                            "Initial READ-ONLY module assignment during moderator provisioning.");
                }
            }
        }

        return toModeratorSummary(saved, getEffectivePermissions(saved.getId()));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ModeratorPermissionDtos.ModeratorSummaryDto updateModeratorStatus(
            Long adminId,
            Long moderatorId,
            ModeratorPermissionDtos.UpdateModeratorStatusRequest req
    ) {
        User admin = requireActiveAdmin(adminId);
        User moderator = requireModeratorAccount(moderatorId);

        String nextStatus = req.status().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("ACTIVE", "SUSPENDED").contains(nextStatus)) {
            throw new ApiExceptions.BadRequestException("Status must be ACTIVE or SUSPENDED.");
        }
        String cleanReason = requireReason(req.reason());
        String prevStatus = moderator.getStatus();

        moderator.setStatus(nextStatus);
        moderator.setPermissionVersion(moderator.getPermissionVersion() + 1L);
        User saved = userRepository.saveAndFlush(moderator);

        if ("SUSPENDED".equals(nextStatus)) {
            refreshTokenRepository.revokeAllActiveForUser(saved.getId());
        }

        String action = "SUSPENDED".equals(nextStatus) ? "MODERATOR_DEACTIVATED" : "MODERATOR_ACTIVATED";
        recordPermissionAudit(
                admin.getId(), admin.getRole(), saved.getId(), null,
                action, null, null,
                toJson(Map.of("status", prevStatus)),
                toJson(Map.of("status", nextStatus, "permissionVersion", saved.getPermissionVersion())),
                cleanReason
        );
        logAdminAction(admin.getId(), action, "USER", saved.getId(),
                "Changed MODERATOR " + saved.getEmail() + " status from " + prevStatus + " to " + nextStatus
                        + ". Reason: " + cleanReason);

        return toModeratorSummary(saved, getEffectivePermissions(saved.getId()));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ModeratorPermissionDtos.EffectiveModulePermissionDto assignModuleReadOnly(
            Long adminId,
            Long moderatorId,
            ModeratorPermissionDtos.AssignModuleReadOnlyRequest req
    ) {
        User admin = requireActiveAdmin(adminId);
        User moderator = requireModeratorAccount(moderatorId);
        String reason = requireReason(req.reason());
        Instant expiresAt = resolveExpiryFromDuration(req.durationHours());

        ModeratorModulePermission saved = assignModuleReadOnlyInternal(admin, moderator, req.moduleKey(), expiresAt, reason);
        return toEffectiveDto(saved, loadModuleMap());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ModeratorPermissionDtos.EffectiveModulePermissionDto updateModeratorModulePermissions(
            Long adminId,
            Long moderatorId,
            String rawModuleKey,
            ModeratorPermissionDtos.UpdateModulePermissionsRequest req
    ) {
        User admin = requireActiveAdmin(adminId);
        User moderator = requireModeratorAccount(moderatorId);
        PermissionModule module = requireGrantableModule(rawModuleKey);
        String reason = requireReason(req.reason());

        validateRequestedFlagsAgainstModule(module, req);

        ModeratorModulePermission existing = permissionRepository
                .findByModeratorUserIdAndModuleKey(moderator.getId(), module.getModuleKey())
                .orElse(null);

        String previousSnapshot = existing != null ? snapshotPermission(existing) : null;
        long nextVersion = moderator.getPermissionVersion() + 1L;
        moderator.setPermissionVersion(nextVersion);
        userRepository.saveAndFlush(moderator);

        ModeratorModulePermission perm = existing != null ? existing : new ModeratorModulePermission();
        perm.setModeratorUserId(moderator.getId());
        perm.setModuleKey(module.getModuleKey());
        perm.setCanRead(req.canRead());
        perm.setCanWrite(req.canWrite());
        perm.setCanCreate(req.canCreate());
        perm.setCanEdit(req.canEdit());
        perm.setCanModify(req.canModify());
        perm.setCanDelete(req.canDelete());
        perm.setActive(perm.hasAnyFlagEnabled());
        perm.setGrantedByAdminId(admin.getId());
        perm.setGrantedAt(Instant.now());
        if (Boolean.TRUE.equals(req.permanent())) {
            perm.setExpiresAt(null);
        } else if (req.durationHours() != null) {
            perm.setExpiresAt(resolveExpiryFromDuration(req.durationHours()));
        }
        perm.setPermissionVersion(nextVersion);

        ModeratorModulePermission saved = permissionRepository.saveAndFlush(perm);
        String actionType = existing == null ? "PERMISSION_GRANTED" : "PERMISSION_MODIFIED";

        recordPermissionAudit(
                admin.getId(), admin.getRole(), moderator.getId(), module.getModuleKey(),
                actionType, null, saved.getId(),
                previousSnapshot, snapshotPermission(saved), reason
        );
        logAdminAction(admin.getId(), actionType, "MODERATOR_PERMISSION", saved.getId(),
                "Updated permissions for MODERATOR " + moderator.getEmail() + " on module " + module.getModuleKey()
                        + ". Reason: " + reason);

        return toEffectiveDto(saved, loadModuleMap());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ModeratorPermissionDtos.EffectiveModulePermissionDto revokePermission(
            Long adminId,
            Long moderatorId,
            ModeratorPermissionDtos.RevokePermissionRequest req
    ) {
        User admin = requireActiveAdmin(adminId);
        User moderator = requireModeratorAccount(moderatorId);
        PermissionModule module = requireGrantableModule(req.moduleKey());
        String reason = requireReason(req.reason());

        ModeratorModulePermission perm = permissionRepository
                .findByModeratorUserIdAndModuleKey(moderator.getId(), module.getModuleKey())
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException(
                        "No permission record exists for moderator #" + moderatorId + " on module " + module.getModuleKey()
                ));

        String previousSnapshot = snapshotPermission(perm);
        String op = req.operation() == null || req.operation().isBlank()
                ? "ALL"
                : req.operation().trim().toUpperCase(Locale.ROOT);

        if ("ALL".equals(op)) {
            perm.setCanRead(false);
            perm.setCanWrite(false);
            perm.setCanCreate(false);
            perm.setCanEdit(false);
            perm.setCanModify(false);
            perm.setCanDelete(false);
            perm.setActive(false);
        } else {
            if (!VALID_OPERATIONS.contains(op)) {
                throw new ApiExceptions.BadRequestException("Unsupported operation to revoke: " + op);
            }
            perm.setExactOperation(op, false);
            if (!perm.hasAnyFlagEnabled()) {
                perm.setActive(false);
            }
        }

        long nextVersion = moderator.getPermissionVersion() + 1L;
        moderator.setPermissionVersion(nextVersion);
        userRepository.saveAndFlush(moderator);

        perm.setPermissionVersion(nextVersion);
        ModeratorModulePermission saved = permissionRepository.saveAndFlush(perm);

        // Mark any previously approved requests on this module/op as REVOKED
        List<ModeratorPermissionRequest> approvedReqs = requestRepository
                .findByModeratorUserIdAndModuleKeyAndStatus(
                        moderator.getId(), module.getModuleKey(), ModeratorPermissionRequest.STATUS_APPROVED
                );
        for (ModeratorPermissionRequest r : approvedReqs) {
            if ("ALL".equals(op) || op.equalsIgnoreCase(r.getGrantedOperation())) {
                r.setStatus(ModeratorPermissionRequest.STATUS_REVOKED);
                requestRepository.save(r);
            }
        }

        recordPermissionAudit(
                admin.getId(), admin.getRole(), moderator.getId(), module.getModuleKey(),
                "PERMISSION_REVOKED", null, saved.getId(),
                previousSnapshot, snapshotPermission(saved), reason
        );
        logAdminAction(admin.getId(), "PERMISSION_REVOKED", "MODERATOR_PERMISSION", saved.getId(),
                "Revoked " + op + " on " + module.getModuleKey() + " for MODERATOR " + moderator.getEmail()
                        + ". Reason: " + reason);

        return toEffectiveDto(saved, loadModuleMap());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void revokeAllPermissions(
            Long adminId,
            Long moderatorId,
            ModeratorPermissionDtos.RevokeAllPermissionsRequest req
    ) {
        User admin = requireActiveAdmin(adminId);
        User moderator = requireModeratorAccount(moderatorId);
        String reason = requireReason(req.reason());

        long nextVersion = moderator.getPermissionVersion() + 1L;
        moderator.setPermissionVersion(nextVersion);
        userRepository.saveAndFlush(moderator);

        List<ModeratorModulePermission> allPerms =
                permissionRepository.findByModeratorUserIdOrderByModuleKeyAsc(moderator.getId());
        for (ModeratorModulePermission perm : allPerms) {
            perm.setCanRead(false);
            perm.setCanWrite(false);
            perm.setCanCreate(false);
            perm.setCanEdit(false);
            perm.setCanModify(false);
            perm.setCanDelete(false);
            perm.setActive(false);
            perm.setPermissionVersion(nextVersion);
            permissionRepository.save(perm);
        }

        List<ModeratorPermissionRequest> moderatorReqs =
                requestRepository.findByModeratorUserIdOrderByCreatedAtDesc(moderator.getId());
        for (ModeratorPermissionRequest r : moderatorReqs) {
            if (ModeratorPermissionRequest.STATUS_APPROVED.equals(r.getStatus())) {
                r.setStatus(ModeratorPermissionRequest.STATUS_REVOKED);
                requestRepository.save(r);
            }
        }

        // Immediately invalidate all active moderator sessions
        refreshTokenRepository.revokeAllActiveForUser(moderator.getId());

        recordPermissionAudit(
                admin.getId(), admin.getRole(), moderator.getId(), null,
                "PERMISSIONS_REVOKED_ALL", null, null,
                null, toJson(Map.of("activePermissions", 0, "sessionsRevoked", true, "permissionVersion", nextVersion)),
                reason
        );
        logAdminAction(admin.getId(), "PERMISSIONS_REVOKED_ALL", "USER", moderator.getId(),
                "Revoked all module permissions and active sessions for MODERATOR " + moderator.getEmail()
                        + ". Reason: " + reason);
    }

    // ── Moderator Permission Request & ADMIN Decision Workflow ───────────────

    @PreAuthorize("hasRole('MODERATOR')")
    @Transactional
    public ModeratorPermissionDtos.PermissionRequestDto submitPermissionRequest(
            Long moderatorId,
            ModeratorPermissionDtos.SubmitPermissionRequestDto req
    ) {
        User moderator = requireActiveModerator(moderatorId);
        PermissionModule module = requireGrantableModule(req.moduleKey());
        String cleanOp = req.requestedOperation().trim().toUpperCase(Locale.ROOT);
        if (!VALID_OPERATIONS.contains(cleanOp)) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Requested operation '" + cleanOp + "' is prohibited. Approval and rejection are strictly ADMIN-only."
            );
        }
        if (!module.supportsOperation(cleanOp)) {
            throw new ApiExceptions.BadRequestException(
                    "Module " + module.getModuleKey() + " does not support operation " + cleanOp + "."
            );
        }
        if (!"READ".equals(cleanOp) && !hasPermission(moderator.getId(), module.getModuleKey(), "READ")) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "You can request elevated operations only for modules already assigned to you with READ access."
            );
        }
        if (req.requestedDurationHours() != null && req.requestedDurationHours() <= 0) {
            throw new ApiExceptions.BadRequestException("Requested duration must be a positive number of hours.");
        }
        String cleanReason = requireReason(req.reason());

        ModeratorPermissionRequest entity = new ModeratorPermissionRequest();
        entity.setModeratorUserId(moderator.getId());
        entity.setModuleKey(module.getModuleKey());
        entity.setRequestedOperation(cleanOp);
        entity.setReason(cleanReason);
        entity.setRequestedDurationHours(req.requestedDurationHours());
        entity.setStatus(ModeratorPermissionRequest.STATUS_PENDING);

        ModeratorPermissionRequest saved = requestRepository.saveAndFlush(entity);

        recordPermissionAudit(
                moderator.getId(), moderator.getRole(), moderator.getId(), module.getModuleKey(),
                "PERMISSION_REQUEST_SUBMITTED", saved.getId(), null,
                null,
                toJson(Map.of(
                        "requestedOperation", cleanOp,
                        "requestedDurationHours", req.requestedDurationHours() == null ? "PERMANENT" : req.requestedDurationHours(),
                        "status", ModeratorPermissionRequest.STATUS_PENDING
                )),
                cleanReason
        );

        return toRequestDto(saved);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    @Transactional(readOnly = true)
    public List<ModeratorPermissionDtos.PermissionRequestDto> listOwnPermissionRequests(Long actorUserId) {
        return requestRepository.findByModeratorUserIdOrderByCreatedAtDesc(actorUserId)
                .stream()
                .map(this::toRequestDto)
                .toList();
    }

    @PreAuthorize("hasRole('MODERATOR')")
    @Transactional
    public ModeratorPermissionDtos.PermissionRequestDto cancelOwnPermissionRequest(Long moderatorId, Long requestId) {
        User moderator = requireActiveModerator(moderatorId);
        ModeratorPermissionRequest req = requestRepository.findById(requestId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Permission request #" + requestId + " not found."));
        if (!req.getModeratorUserId().equals(moderator.getId())) {
            throw new ApiExceptions.ForbiddenOperationException("You can cancel only your own permission requests.");
        }
        if (!ModeratorPermissionRequest.STATUS_PENDING.equals(req.getStatus())) {
            throw new ApiExceptions.ConflictException("Only PENDING permission requests can be cancelled.");
        }
        req.setStatus(ModeratorPermissionRequest.STATUS_CANCELLED);
        ModeratorPermissionRequest saved = requestRepository.saveAndFlush(req);

        recordPermissionAudit(
                moderator.getId(), moderator.getRole(), moderator.getId(), saved.getModuleKey(),
                "PERMISSION_REQUEST_CANCELLED", saved.getId(), null,
                toJson(Map.of("status", ModeratorPermissionRequest.STATUS_PENDING)),
                toJson(Map.of("status", ModeratorPermissionRequest.STATUS_CANCELLED)),
                "Moderator cancelled own pending permission request."
        );

        return toRequestDto(saved);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public List<ModeratorPermissionDtos.PermissionRequestDto> listAllPermissionRequests(String statusFilter) {
        List<ModeratorPermissionRequest> rows;
        if (statusFilter != null && !statusFilter.isBlank() && !"ALL".equalsIgnoreCase(statusFilter)) {
            rows = requestRepository.findByStatusOrderByCreatedAtAsc(statusFilter.trim().toUpperCase(Locale.ROOT));
        } else {
            rows = requestRepository.findAllByOrderByCreatedAtDesc();
        }
        return rows.stream().map(this::toRequestDto).toList();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ModeratorPermissionDtos.PermissionRequestDto approvePermissionRequest(
            Long adminId,
            Long requestId,
            ModeratorPermissionDtos.ApprovePermissionRequestDto decision
    ) {
        User admin = requireActiveAdmin(adminId);
        ModeratorPermissionRequest req = requestRepository.findById(requestId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Permission request #" + requestId + " not found."));
        if (!ModeratorPermissionRequest.STATUS_PENDING.equals(req.getStatus())) {
            throw new ApiExceptions.ConflictException("Only PENDING permission requests can be approved (current: " + req.getStatus() + ").");
        }
        User moderator = requireModeratorAccount(req.getModeratorUserId());
        PermissionModule module = requireGrantableModule(req.getModuleKey());

        String effectiveOp = (decision.approvedOperation() != null && !decision.approvedOperation().isBlank())
                ? decision.approvedOperation().trim().toUpperCase(Locale.ROOT)
                : req.getRequestedOperation();

        if (!VALID_OPERATIONS.contains(effectiveOp)) {
            throw new ApiExceptions.ForbiddenOperationException("Operation '" + effectiveOp + "' cannot be granted to a moderator.");
        }
        if (!module.supportsOperation(effectiveOp)) {
            throw new ApiExceptions.BadRequestException(
                    "Module " + module.getModuleKey() + " does not support operation " + effectiveOp + "."
            );
        }

        String decisionReason = requireReason(decision.decisionReason());
        Instant now = Instant.now();
        Instant expiresAt = null;
        if (!Boolean.TRUE.equals(decision.permanent())) {
            Integer hours = decision.durationHours() != null ? decision.durationHours() : req.getRequestedDurationHours();
            expiresAt = resolveExpiryFromDuration(hours);
        }

        ModeratorModulePermission existing = permissionRepository
                .findByModeratorUserIdAndModuleKey(moderator.getId(), module.getModuleKey())
                .orElse(null);
        String previousSnapshot = existing != null ? snapshotPermission(existing) : null;

        long nextVersion = moderator.getPermissionVersion() + 1L;
        moderator.setPermissionVersion(nextVersion);
        userRepository.saveAndFlush(moderator);

        ModeratorModulePermission perm = existing != null ? existing : new ModeratorModulePermission();
        perm.setModeratorUserId(moderator.getId());
        perm.setModuleKey(module.getModuleKey());
        if (existing == null || !existing.isActive()) {
            perm.setCanRead(true); // Ensure module remains readable when any operation is approved
        }
        // Activate ONLY the explicitly approved operation (independent flag; WRITE never implies CREATE/EDIT/MODIFY/DELETE)
        perm.setExactOperation(effectiveOp, true);
        perm.setActive(true);
        perm.setGrantedByAdminId(admin.getId());
        perm.setGrantedAt(now);
        perm.setExpiresAt(expiresAt);
        perm.setPermissionVersion(nextVersion);

        ModeratorModulePermission savedPerm = permissionRepository.saveAndFlush(perm);

        req.setStatus(ModeratorPermissionRequest.STATUS_APPROVED);
        req.setReviewedByAdminId(admin.getId());
        req.setReviewedAt(now);
        req.setDecisionReason(decisionReason);
        req.setGrantedOperation(effectiveOp);
        req.setGrantedExpiresAt(expiresAt);
        ModeratorPermissionRequest savedReq = requestRepository.saveAndFlush(req);

        recordPermissionAudit(
                admin.getId(), admin.getRole(), moderator.getId(), module.getModuleKey(),
                "PERMISSION_REQUEST_APPROVED", savedReq.getId(), savedPerm.getId(),
                previousSnapshot, snapshotPermission(savedPerm), decisionReason
        );
        logAdminAction(admin.getId(), "PERMISSION_REQUEST_APPROVED", "MODERATOR_PERMISSION_REQUEST", savedReq.getId(),
                "Approved " + effectiveOp + " on " + module.getModuleKey() + " for MODERATOR " + moderator.getEmail()
                        + (expiresAt != null ? " until " + expiresAt : " (permanent)") + ". Reason: " + decisionReason);

        return toRequestDto(savedReq);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ModeratorPermissionDtos.PermissionRequestDto rejectPermissionRequest(
            Long adminId,
            Long requestId,
            ModeratorPermissionDtos.RejectPermissionRequestDto decision
    ) {
        User admin = requireActiveAdmin(adminId);
        ModeratorPermissionRequest req = requestRepository.findById(requestId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Permission request #" + requestId + " not found."));
        if (!ModeratorPermissionRequest.STATUS_PENDING.equals(req.getStatus())) {
            throw new ApiExceptions.ConflictException("Only PENDING permission requests can be rejected (current: " + req.getStatus() + ").");
        }
        String decisionReason = requireReason(decision.decisionReason());

        req.setStatus(ModeratorPermissionRequest.STATUS_REJECTED);
        req.setReviewedByAdminId(admin.getId());
        req.setReviewedAt(Instant.now());
        req.setDecisionReason(decisionReason);
        ModeratorPermissionRequest savedReq = requestRepository.saveAndFlush(req);

        recordPermissionAudit(
                admin.getId(), admin.getRole(), savedReq.getModeratorUserId(), savedReq.getModuleKey(),
                "PERMISSION_REQUEST_REJECTED", savedReq.getId(), null,
                toJson(Map.of("status", ModeratorPermissionRequest.STATUS_PENDING)),
                toJson(Map.of("status", ModeratorPermissionRequest.STATUS_REJECTED)),
                decisionReason
        );
        logAdminAction(admin.getId(), "PERMISSION_REQUEST_REJECTED", "MODERATOR_PERMISSION_REQUEST", savedReq.getId(),
                "Rejected permission request #" + savedReq.getId() + " (" + savedReq.getModuleKey() + ":"
                        + savedReq.getRequestedOperation() + "). Reason: " + decisionReason);

        return toRequestDto(savedReq);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public List<ModeratorPermissionDtos.PermissionAuditEntryDto> getModeratorAuditHistory(Long moderatorId) {
        requireModeratorAccount(moderatorId);
        return permAuditRepository.findByModeratorUserIdOrderByCreatedAtDesc(moderatorId)
                .stream()
                .map(this::toAuditDto)
                .toList();
    }

    @Scheduled(fixedDelay = 300_000L)
    @Transactional
    public int expirePermissions() {
        Instant now = Instant.now();
        List<ModeratorModulePermission> expiredPerms =
                permissionRepository.findByActiveTrueAndExpiresAtNotNullAndExpiresAtLessThanEqual(now);

        for (ModeratorModulePermission perm : expiredPerms) {
            String previousSnapshot = snapshotPermission(perm);
            perm.setActive(false);
            perm.setCanRead(false);
            perm.setCanWrite(false);
            perm.setCanCreate(false);
            perm.setCanEdit(false);
            perm.setCanModify(false);
            perm.setCanDelete(false);
            permissionRepository.save(perm);

            userRepository.findById(perm.getModeratorUserId()).ifPresent(mod -> {
                mod.setPermissionVersion(mod.getPermissionVersion() + 1L);
                userRepository.save(mod);
            });

            recordPermissionAudit(
                    null, "SYSTEM", perm.getModeratorUserId(), perm.getModuleKey(),
                    "PERMISSION_EXPIRED", null, perm.getId(),
                    previousSnapshot, snapshotPermission(perm),
                    "Temporary moderator permission expired automatically at " + perm.getExpiresAt()
            );
        }

        List<ModeratorPermissionRequest> expiredReqs = requestRepository
                .findByStatusAndGrantedExpiresAtNotNullAndGrantedExpiresAtLessThanEqual(
                        ModeratorPermissionRequest.STATUS_APPROVED, now
                );
        for (ModeratorPermissionRequest r : expiredReqs) {
            r.setStatus(ModeratorPermissionRequest.STATUS_EXPIRED);
            requestRepository.save(r);
        }
        return expiredPerms.size();
    }

    // ── Internal Helpers ─────────────────────────────────────────────────────

    private ModeratorModulePermission assignModuleReadOnlyInternal(
            User admin,
            User moderator,
            String rawModuleKey,
            Instant expiresAt,
            String reason
    ) {
        PermissionModule module = requireGrantableModule(rawModuleKey);
        ModeratorModulePermission existing = permissionRepository
                .findByModeratorUserIdAndModuleKey(moderator.getId(), module.getModuleKey())
                .orElse(null);
        String previousSnapshot = existing != null ? snapshotPermission(existing) : null;

        long nextVersion = moderator.getPermissionVersion() + 1L;
        moderator.setPermissionVersion(nextVersion);
        userRepository.saveAndFlush(moderator);

        ModeratorModulePermission perm = existing != null ? existing : new ModeratorModulePermission();
        perm.setModeratorUserId(moderator.getId());
        perm.setModuleKey(module.getModuleKey());
        perm.setCanRead(true);
        perm.setCanWrite(false);
        perm.setCanCreate(false);
        perm.setCanEdit(false);
        perm.setCanModify(false);
        perm.setCanDelete(false);
        perm.setActive(true);
        perm.setGrantedByAdminId(admin.getId());
        perm.setGrantedAt(Instant.now());
        perm.setExpiresAt(expiresAt);
        perm.setPermissionVersion(nextVersion);

        ModeratorModulePermission saved = permissionRepository.saveAndFlush(perm);
        recordPermissionAudit(
                admin.getId(), admin.getRole(), moderator.getId(), module.getModuleKey(),
                "MODULE_ASSIGNED_READ_ONLY", null, saved.getId(),
                previousSnapshot, snapshotPermission(saved), reason
        );
        logAdminAction(admin.getId(), "MODULE_ASSIGNED_READ_ONLY", "MODERATOR_PERMISSION", saved.getId(),
                "Assigned READ-ONLY access on " + module.getModuleKey() + " to MODERATOR " + moderator.getEmail());
        return saved;
    }

    private void validateRequestedFlagsAgainstModule(
            PermissionModule module,
            ModeratorPermissionDtos.UpdateModulePermissionsRequest req
    ) {
        if (req.canRead() && !module.isSupportsRead()) {
            throw new ApiExceptions.BadRequestException(module.getModuleKey() + " does not support READ.");
        }
        if (req.canWrite() && !module.isSupportsWrite()) {
            throw new ApiExceptions.BadRequestException(module.getModuleKey() + " does not support WRITE.");
        }
        if (req.canCreate() && !module.isSupportsCreate()) {
            throw new ApiExceptions.BadRequestException(module.getModuleKey() + " does not support CREATE.");
        }
        if (req.canEdit() && !module.isSupportsEdit()) {
            throw new ApiExceptions.BadRequestException(module.getModuleKey() + " does not support EDIT.");
        }
        if (req.canModify() && !module.isSupportsModify()) {
            throw new ApiExceptions.BadRequestException(module.getModuleKey() + " does not support MODIFY.");
        }
        if (req.canDelete() && !module.isSupportsDelete()) {
            throw new ApiExceptions.BadRequestException(module.getModuleKey() + " does not support DELETE.");
        }
    }

    private PermissionModule requireGrantableModule(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new ApiExceptions.BadRequestException("Module key is required.");
        }
        String key = rawKey.trim().toUpperCase(Locale.ROOT);
        if (ADMIN_ONLY_MODULES.contains(key)) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Module " + key + " is strictly ADMIN-only and can never be granted to moderators."
            );
        }
        PermissionModule module = moduleRepository.findById(key)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Unknown permission module: " + key));
        if (!module.isAllowModeratorGrant()) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Module " + key + " is strictly ADMIN-only and can never be granted to moderators."
            );
        }
        return module;
    }

    private User requireActiveAdmin(Long adminId) {
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ApiExceptions.ForbiddenOperationException("Administrator account not found."));
        if (!UserRole.ADMIN.name().equalsIgnoreCase(admin.getRole()) || !"ACTIVE".equalsIgnoreCase(admin.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Only the active designated ADMIN can perform this action.");
        }
        return admin;
    }

    private User requireActiveModerator(Long moderatorId) {
        User moderator = requireModeratorAccount(moderatorId);
        if (!"ACTIVE".equalsIgnoreCase(moderator.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Moderator account is not active.");
        }
        return moderator;
    }

    private User requireModeratorAccount(Long moderatorId) {
        User user = userRepository.findById(moderatorId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Moderator #" + moderatorId + " not found."));
        if (!UserRole.MODERATOR.name().equalsIgnoreCase(user.getRole())) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Target account #" + moderatorId + " is not a MODERATOR account (cannot alter ADMIN or customer roles here)."
            );
        }
        return user;
    }

    private static Instant resolveExpiryFromDuration(Integer durationHours) {
        if (durationHours == null) return null;
        if (durationHours <= 0 || durationHours > 8760) {
            throw new ApiExceptions.BadRequestException("Temporary permission duration must be between 1 and 8760 hours.");
        }
        return Instant.now().plus(durationHours, ChronoUnit.HOURS);
    }

    private static String requireReason(String reason) {
        if (reason == null || reason.trim().length() < 5) {
            throw new ApiExceptions.BadRequestException("A clear audit reason (minimum 5 characters) is mandatory.");
        }
        return reason.trim();
    }

    private static void validateStrongPassword(String password) {
        if (password == null || password.length() < 12) {
            throw new ApiExceptions.BadRequestException("Moderator password must be at least 12 characters long.");
        }
        boolean hasUpper = password.chars().anyMatch(Character::isUpperCase);
        boolean hasLower = password.chars().anyMatch(Character::isLowerCase);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        boolean hasSpecial = password.chars().anyMatch(ch -> !Character.isLetterOrDigit(ch));
        if (!hasUpper || !hasLower || !hasDigit || !hasSpecial) {
            throw new ApiExceptions.BadRequestException(
                    "Moderator password must include uppercase, lowercase, a digit, and a special character."
            );
        }
    }

    private Map<String, PermissionModule> loadModuleMap() {
        Map<String, PermissionModule> map = new LinkedHashMap<>();
        for (PermissionModule m : moduleRepository.findAll()) {
            map.put(m.getModuleKey(), m);
        }
        return map;
    }

    private ModeratorPermissionDtos.EffectiveModulePermissionDto toEffectiveDto(
            ModeratorModulePermission p,
            Map<String, PermissionModule> modules
    ) {
        PermissionModule mod = modules.get(p.getModuleKey());
        String displayName = mod != null ? mod.getDisplayName() : p.getModuleKey();
        String adminEmail = userRepository.findById(p.getGrantedByAdminId()).map(User::getEmail).orElse("admin");
        return new ModeratorPermissionDtos.EffectiveModulePermissionDto(
                p.getId(),
                p.getModuleKey(),
                displayName,
                p.isCanRead(),
                p.isCanWrite(),
                p.isCanCreate(),
                p.isCanEdit(),
                p.isCanModify(),
                p.isCanDelete(),
                p.isActive(),
                p.getGrantedByAdminId(),
                adminEmail,
                p.getGrantedAt(),
                p.getExpiresAt(),
                p.getPermissionVersion(),
                p.getUpdatedAt()
        );
    }

    private ModeratorPermissionDtos.ModeratorSummaryDto toModeratorSummary(
            User m,
            List<ModeratorPermissionDtos.EffectiveModulePermissionDto> perms
    ) {
        return new ModeratorPermissionDtos.ModeratorSummaryDto(
                m.getId(),
                m.getFullName(),
                m.getEmail(),
                m.getPhone(),
                m.getRole(),
                m.getStatus(),
                m.getCity(),
                m.isMustChangePassword(),
                m.getPermissionVersion(),
                m.getCreatedAt(),
                m.getUpdatedAt(),
                perms
        );
    }

    private ModeratorPermissionDtos.PermissionRequestDto toRequestDto(ModeratorPermissionRequest r) {
        User mod = userRepository.findById(r.getModeratorUserId()).orElse(null);
        String reviewerEmail = r.getReviewedByAdminId() == null
                ? null
                : userRepository.findById(r.getReviewedByAdminId()).map(User::getEmail).orElse(null);
        String moduleName = moduleRepository.findById(r.getModuleKey())
                .map(PermissionModule::getDisplayName)
                .orElse(r.getModuleKey());
        return new ModeratorPermissionDtos.PermissionRequestDto(
                r.getId(),
                r.getModeratorUserId(),
                mod != null ? mod.getFullName() : "Moderator #" + r.getModeratorUserId(),
                mod != null ? mod.getEmail() : "",
                r.getModuleKey(),
                moduleName,
                r.getRequestedOperation(),
                r.getReason(),
                r.getRequestedDurationHours(),
                r.getStatus(),
                r.getReviewedByAdminId(),
                reviewerEmail,
                r.getReviewedAt(),
                r.getDecisionReason(),
                r.getGrantedOperation(),
                r.getGrantedExpiresAt(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }

    private ModeratorPermissionDtos.PermissionAuditEntryDto toAuditDto(ModeratorPermissionAuditLog log) {
        String actorEmail = log.getActorUserId() == null
                ? "SYSTEM"
                : userRepository.findById(log.getActorUserId()).map(User::getEmail).orElse("user#" + log.getActorUserId());
        String modEmail = userRepository.findById(log.getModeratorUserId())
                .map(User::getEmail)
                .orElse("moderator#" + log.getModeratorUserId());
        return new ModeratorPermissionDtos.PermissionAuditEntryDto(
                log.getId(),
                log.getActorUserId(),
                log.getActorRole(),
                actorEmail,
                log.getModeratorUserId(),
                modEmail,
                log.getModuleKey(),
                log.getActionType(),
                log.getRelatedRequestId(),
                log.getRelatedPermissionId(),
                log.getPreviousValuesJson(),
                log.getNewValuesJson(),
                log.getReason(),
                log.getCreatedAt()
        );
    }

    private String snapshotPermission(ModeratorModulePermission p) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("moduleKey", p.getModuleKey());
        snap.put("active", p.isActive());
        snap.put("canRead", p.isCanRead());
        snap.put("canWrite", p.isCanWrite());
        snap.put("canCreate", p.isCanCreate());
        snap.put("canEdit", p.isCanEdit());
        snap.put("canModify", p.isCanModify());
        snap.put("canDelete", p.isCanDelete());
        snap.put("expiresAt", p.getExpiresAt() != null ? p.getExpiresAt().toString() : null);
        snap.put("permissionVersion", p.getPermissionVersion());
        return toJson(snap);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return String.valueOf(value);
        }
    }

    private void recordPermissionAudit(
            Long actorUserId,
            String actorRole,
            Long moderatorUserId,
            String moduleKey,
            String actionType,
            Long relatedRequestId,
            Long relatedPermissionId,
            String previousValuesJson,
            String newValuesJson,
            String reason
    ) {
        ModeratorPermissionAuditLog entry = new ModeratorPermissionAuditLog();
        entry.setActorUserId(actorUserId);
        entry.setActorRole(actorRole);
        entry.setModeratorUserId(moderatorUserId);
        entry.setModuleKey(moduleKey);
        entry.setActionType(actionType);
        entry.setRelatedRequestId(relatedRequestId);
        entry.setRelatedPermissionId(relatedPermissionId);
        entry.setPreviousValuesJson(previousValuesJson);
        entry.setNewValuesJson(newValuesJson);
        entry.setReason(reason);
        permAuditRepository.save(entry);
    }

    private void logAdminAction(Long adminId, String actionType, String targetType, Long targetId, String summary) {
        AdminActivityLog entry = new AdminActivityLog();
        entry.setAdminId(adminId);
        entry.setActionType(actionType);
        entry.setTargetType(targetType);
        entry.setTargetId(targetId);
        entry.setSummary(summary);
        adminAuditRepository.save(entry);
    }
}
