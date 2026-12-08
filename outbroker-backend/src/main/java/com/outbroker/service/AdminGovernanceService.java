package com.outbroker.service;

import com.outbroker.common.ApiExceptions;
import com.outbroker.dto.AdminGovernanceDtos;
import com.outbroker.dto.PropertyDtos;
import com.outbroker.entity.AdminActivityLog;
import com.outbroker.entity.GpsVerificationLog;
import com.outbroker.entity.Notification;
import com.outbroker.entity.Property;
import com.outbroker.entity.PropertyApprovalHistory;
import com.outbroker.entity.PropertyReport;
import com.outbroker.entity.SystemSetting;
import com.outbroker.entity.User;
import com.outbroker.entity.UserRole;
import com.outbroker.repository.AdminActivityLogRepository;
import com.outbroker.repository.GpsVerificationLogRepository;
import com.outbroker.repository.NotificationRepository;
import com.outbroker.repository.PropertyApprovalHistoryRepository;
import com.outbroker.repository.PropertyReportRepository;
import com.outbroker.repository.PropertyRepository;
import com.outbroker.repository.RefreshTokenRepository;
import com.outbroker.repository.SystemSettingRepository;
import com.outbroker.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Authoritative Admin Governance Service powering:
 * - Module 7: User Management (all 6 canonical roles, suspend/activate, session revocation)
 * - Module 8: Reported Properties (resolve/dismiss + optional listing suspension)
 * - Module 9: Analytics (real DB aggregations across listings, roles, cities, GPS checks)
 * - Module 10: Admin Activity Logs (paginated, filterable append-only audit trail)
 * - Module 11: Settings (validated system_settings management)
 */
@Service
public class AdminGovernanceService {

    private record SettingSpec(String description, String valueType, long min, long max) {}

    private static final Map<String, SettingSpec> SETTING_SPECS = Map.of(
            "default_geofence_radius_meters",
            new SettingSpec("Default geofence verification radius around property coordinates (meters).", "INTEGER", 25, 2000),
            "max_gps_accuracy_threshold_meters",
            new SettingSpec("Maximum allowable GPS accuracy radius for live owner verification (meters).", "INTEGER", 5, 500),
            "reapproval_on_critical_edit",
            new SettingSpec("Force PENDING_APPROVAL re-review when price, address, or structural specs change.", "BOOLEAN", 0, 1),
            "duplicate_radius_meters",
            new SettingSpec("Spatial radius threshold used to flag potential duplicate property submissions (meters).", "INTEGER", 10, 1000),
            "listing_expiry_days",
            new SettingSpec("Number of days an approved listing remains active before renewal check.", "INTEGER", 7, 365),
            "document_retention_days",
            new SettingSpec("Minimum retention period for ownership verification documents after archival (days).", "INTEGER", 30, 3650)
    );

    private final UserRepository userRepository;
    private final PropertyRepository propertyRepository;
    private final PropertyReportRepository reportRepository;
    private final PropertyApprovalHistoryRepository approvalHistoryRepository;
    private final GpsVerificationLogRepository gpsLogRepository;
    private final AdminActivityLogRepository auditLogRepository;
    private final SystemSettingRepository settingRepository;
    private final NotificationRepository notificationRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    public AdminGovernanceService(
            UserRepository userRepository,
            PropertyRepository propertyRepository,
            PropertyReportRepository reportRepository,
            PropertyApprovalHistoryRepository approvalHistoryRepository,
            GpsVerificationLogRepository gpsLogRepository,
            AdminActivityLogRepository auditLogRepository,
            SystemSettingRepository settingRepository,
            NotificationRepository notificationRepository,
            RefreshTokenRepository refreshTokenRepository
    ) {
        this.userRepository = userRepository;
        this.propertyRepository = propertyRepository;
        this.reportRepository = reportRepository;
        this.approvalHistoryRepository = approvalHistoryRepository;
        this.gpsLogRepository = gpsLogRepository;
        this.auditLogRepository = auditLogRepository;
        this.settingRepository = settingRepository;
        this.notificationRepository = notificationRepository;
        this.refreshTokenRepository = refreshTokenRepository;
    }

    // ── Module 7: User Management ────────────────────────────────────────────

    @Transactional(readOnly = true)
    public PropertyDtos.PagedResponse<AdminGovernanceDtos.AdminUserRowDto> listUsers(
            String search,
            String role,
            String status,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));

        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (role != null && !role.isBlank() && !"ALL".equalsIgnoreCase(role)) {
                UserRole parsed = UserRole.parse(role)
                        .orElseThrow(() -> new ApiExceptions.BadRequestException("Unsupported role filter: " + role));
                preds.add(cb.equal(cb.upper(root.get("role")), parsed.name()));
            }
            if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
                preds.add(cb.equal(cb.upper(root.get("status")), status.trim().toUpperCase(Locale.ROOT)));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                preds.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern),
                        cb.like(cb.lower(root.get("phone")), pattern),
                        cb.like(cb.lower(root.get("city")), pattern)
                ));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };

        Page<User> result = userRepository.findAll(
                spec,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"))
        );

        List<AdminGovernanceDtos.AdminUserRowDto> rows = result.getContent().stream()
                .map(this::toUserRow)
                .toList();

        return new PropertyDtos.PagedResponse<>(
                rows, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages()
        );
    }

    @Transactional
    public AdminGovernanceDtos.AdminUserRowDto updateUserStatus(
            Long targetUserId,
            Long actingAdminId,
            AdminGovernanceDtos.UpdateUserStatusRequest request
    ) {
        User admin = requireActiveAdmin(actingAdminId);
        if (request == null || request.status() == null || request.status().isBlank()) {
            throw new ApiExceptions.BadRequestException("Target user status (ACTIVE or SUSPENDED) is required.");
        }
        String nextStatus = request.status().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("ACTIVE", "SUSPENDED").contains(nextStatus)) {
            throw new ApiExceptions.BadRequestException("Status must be either ACTIVE or SUSPENDED.");
        }
        String reason = request.reason() != null ? request.reason().trim() : "";
        if (reason.length() < 5) {
            throw new ApiExceptions.BadRequestException("An administrative reason (min 5 characters) is mandatory.");
        }

        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("User #" + targetUserId + " not found."));

        if ("ADMIN".equalsIgnoreCase(target.getRole()) || target.getId().equals(admin.getId())) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "The designated platform administrator account cannot be suspended via User Management."
            );
        }

        String previousStatus = target.getStatus();
        target.setStatus(nextStatus);
        User saved = userRepository.save(target);

        if ("SUSPENDED".equals(nextStatus)) {
            refreshTokenRepository.revokeAllActiveForUser(saved.getId());
        }

        logAdminAction(
                admin.getId(),
                "SUSPENDED".equals(nextStatus) ? "USER_SUSPENDED" : "USER_ACTIVATED",
                "USER",
                saved.getId(),
                "Changed user #" + saved.getId() + " (" + saved.getEmail() + ", role=" + saved.getRole()
                        + ") from " + previousStatus + " to " + nextStatus + ". Reason: " + reason
        );

        notifyUser(
                saved.getId(),
                null,
                "SUSPENDED".equals(nextStatus) ? "Account Suspended" : "Account Reactivated",
                "SUSPENDED".equals(nextStatus)
                        ? "Your OUTBROKER account was suspended by an administrator. Reason: " + reason
                        : "Your OUTBROKER account has been reactivated. Note: " + reason,
                "SYSTEM"
        );

        return toUserRow(saved);
    }

    // ── Module 8: Reported Properties ────────────────────────────────────────

    @Transactional(readOnly = true)
    public PropertyDtos.PagedResponse<AdminGovernanceDtos.PropertyReportRowDto> listReports(
            String status,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        PageRequest pageable = PageRequest.of(safePage, safeSize);

        Page<PropertyReport> result = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status))
                ? reportRepository.findByStatusIgnoreCaseOrderByCreatedAtDesc(status.trim().toUpperCase(Locale.ROOT), pageable)
                : reportRepository.findAllByOrderByCreatedAtDesc(pageable);

        List<PropertyReport> reports = result.getContent();
        Map<Long, Property> propMap = loadPropertiesByIds(
                reports.stream().map(PropertyReport::getPropertyId).collect(Collectors.toSet())
        );
        Map<Long, User> userMap = loadUsersByIds(
                reports.stream().map(PropertyReport::getReporterId).collect(Collectors.toSet())
        );

        List<AdminGovernanceDtos.PropertyReportRowDto> rows = reports.stream().map(r -> {
            Property p = propMap.get(r.getPropertyId());
            User reporter = userMap.get(r.getReporterId());
            return new AdminGovernanceDtos.PropertyReportRowDto(
                    r.getId(),
                    r.getPropertyId(),
                    p != null ? p.getTitle() : "Property #" + r.getPropertyId(),
                    p != null ? p.getStatus() : "UNKNOWN",
                    r.getReporterId(),
                    reporter != null ? reporter.getFullName() : "User #" + r.getReporterId(),
                    reporter != null ? reporter.getEmail() : "",
                    r.getReasonCategory(),
                    r.getDetails(),
                    r.getStatus(),
                    r.getResolvedByAdminId(),
                    r.getResolutionNote(),
                    r.getCreatedAt()
            );
        }).toList();

        return new PropertyDtos.PagedResponse<>(
                rows, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages()
        );
    }

    @Transactional
    public AdminGovernanceDtos.PropertyReportRowDto resolveReport(
            Long reportId,
            Long actingAdminId,
            AdminGovernanceDtos.ResolveReportRequest request
    ) {
        User admin = requireActivePortalActor(actingAdminId);
        if (request == null || request.status() == null || request.status().isBlank()) {
            throw new ApiExceptions.BadRequestException("Resolution status (RESOLVED or DISMISSED) is required.");
        }
        String nextStatus = request.status().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("RESOLVED", "DISMISSED").contains(nextStatus)) {
            throw new ApiExceptions.BadRequestException("Report resolution status must be RESOLVED or DISMISSED.");
        }
        String note = request.resolutionNote() != null ? request.resolutionNote().trim() : "";
        if (note.length() < 5) {
            throw new ApiExceptions.BadRequestException("Resolution note (min 5 characters) is mandatory.");
        }

        PropertyReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property report #" + reportId + " not found."));

        report.setStatus(nextStatus);
        report.setResolvedByAdminId(admin.getId());
        report.setResolutionNote(note);
        PropertyReport saved = reportRepository.save(report);

        Property property = propertyRepository.findById(report.getPropertyId()).orElse(null);
        if (request.suspendListing() && property != null && !"DELETED".equalsIgnoreCase(property.getStatus())) {
            String prevPropStatus = property.getStatus();
            property.setStatus("SUSPENDED");
            property.setVerifiedBadge(false);
            property.setRejectionReason("Suspended due to verified user report #" + report.getId() + ": " + note);
            property.setReviewedByAdminId(admin.getId());
            property.setReviewedAt(Instant.now());
            propertyRepository.save(property);

            PropertyApprovalHistory h = new PropertyApprovalHistory();
            h.setPropertyId(property.getId());
            h.setAdminId(admin.getId());
            h.setAdminEmail(admin.getEmail());
            h.setActionType("SUSPENDED");
            h.setPreviousStatus(prevPropStatus);
            h.setNewStatus("SUSPENDED");
            h.setDecisionNote("Suspended via report #" + report.getId() + ": " + note);
            approvalHistoryRepository.save(h);

            notifyUser(
                    property.getOwnerId(),
                    property.getId(),
                    "Property Listing Suspended",
                    "Your listing \"" + property.getTitle() + "\" was suspended following a compliance report. Note: " + note,
                    "SYSTEM"
            );
        }

        logAdminAction(
                admin.getId(),
                "REPORT_" + nextStatus,
                "PROPERTY_REPORT",
                saved.getId(),
                nextStatus + " report #" + saved.getId() + " on property #" + saved.getPropertyId()
                        + (request.suspendListing() ? " (listing suspended)" : "") + ". Note: " + note
        );

        User reporter = userRepository.findById(saved.getReporterId()).orElse(null);
        return new AdminGovernanceDtos.PropertyReportRowDto(
                saved.getId(),
                saved.getPropertyId(),
                property != null ? property.getTitle() : "Property #" + saved.getPropertyId(),
                property != null ? property.getStatus() : "UNKNOWN",
                saved.getReporterId(),
                reporter != null ? reporter.getFullName() : "User #" + saved.getReporterId(),
                reporter != null ? reporter.getEmail() : "",
                saved.getReasonCategory(),
                saved.getDetails(),
                saved.getStatus(),
                saved.getResolvedByAdminId(),
                saved.getResolutionNote(),
                saved.getCreatedAt()
        );
    }

    // ── Module 9: Analytics ──────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public AdminGovernanceDtos.AdminAnalyticsResponse getAnalytics() {
        List<Property> allProperties = propertyRepository.findAll();
        long pending = 0;
        long underReview = 0;
        long approved = 0;
        long rejected = 0;
        long changesRequested = 0;
        long suspended = 0;
        long deleted = 0;

        Map<String, Long> byCity = new LinkedHashMap<>();
        Map<String, Long> byPurpose = new LinkedHashMap<>();
        Map<String, Long> byType = new LinkedHashMap<>();

        for (Property p : allProperties) {
            String st = p.getStatus() != null ? p.getStatus().toUpperCase(Locale.ROOT) : "UNKNOWN";
            switch (st) {
                case "PENDING_APPROVAL", "RESUBMITTED" -> pending++;
                case "UNDER_REVIEW" -> underReview++;
                case "APPROVED" -> approved++;
                case "REJECTED" -> rejected++;
                case "CHANGES_REQUESTED" -> changesRequested++;
                case "SUSPENDED", "DEACTIVATED" -> suspended++;
                case "DELETED" -> deleted++;
                default -> { /* ignore */ }
            }
            if (!"DELETED".equals(st)) {
                String cityKey = p.getCity() != null && !p.getCity().isBlank() ? p.getCity().trim() : "Unspecified";
                byCity.merge(cityKey, 1L, Long::sum);
                String purposeKey = p.getPurpose() != null && !p.getPurpose().isBlank() ? p.getPurpose().toUpperCase(Locale.ROOT) : "OTHER";
                byPurpose.merge(purposeKey, 1L, Long::sum);
                String typeKey = p.getPropertyType() != null && !p.getPropertyType().isBlank() ? p.getPropertyType().toUpperCase(Locale.ROOT) : "OTHER";
                byType.merge(typeKey, 1L, Long::sum);
            }
        }

        long activeListings = allProperties.size() - deleted;
        long decided = approved + rejected;
        double approvalRate = decided > 0 ? Math.round((approved * 1000.0) / decided) / 10.0 : 0.0;

        Map<String, Long> usersByRole = new LinkedHashMap<>();
        for (UserRole role : UserRole.values()) {
            usersByRole.put(role.name(), userRepository.countByRoleIgnoreCase(role.name()));
        }
        long totalUsers = userRepository.count();
        long activeUsers = userRepository.countByStatusIgnoreCase("ACTIVE");
        long suspendedUsers = userRepository.countByStatusIgnoreCase("SUSPENDED");

        long openReports = reportRepository.countByStatusIgnoreCase("OPEN");
        long resolvedReports = reportRepository.countByStatusIgnoreCase("RESOLVED")
                + reportRepository.countByStatusIgnoreCase("DISMISSED");

        Map<String, Long> gpsByResult = new LinkedHashMap<>();
        for (GpsVerificationLog log : gpsLogRepository.findAll()) {
            String resKey = log.getResult() != null ? log.getResult().toUpperCase(Locale.ROOT) : "UNKNOWN";
            gpsByResult.merge(resKey, 1L, Long::sum);
        }

        return new AdminGovernanceDtos.AdminAnalyticsResponse(
                activeListings,
                pending,
                underReview,
                approved,
                rejected,
                changesRequested,
                suspended,
                deleted,
                approvalRate,
                openReports,
                resolvedReports,
                totalUsers,
                activeUsers,
                suspendedUsers,
                usersByRole,
                byCity,
                byPurpose,
                byType,
                gpsByResult
        );
    }

    // ── Module 10: Admin Activity Logs ───────────────────────────────────────

    @Transactional(readOnly = true)
    public PropertyDtos.PagedResponse<AdminGovernanceDtos.AdminActivityLogRowDto> listActivityLogs(
            String actionType,
            String targetType,
            String search,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));

        Specification<AdminActivityLog> spec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (actionType != null && !actionType.isBlank() && !"ALL".equalsIgnoreCase(actionType)) {
                preds.add(cb.equal(cb.upper(root.get("actionType")), actionType.trim().toUpperCase(Locale.ROOT)));
            }
            if (targetType != null && !targetType.isBlank() && !"ALL".equalsIgnoreCase(targetType)) {
                preds.add(cb.equal(cb.upper(root.get("targetType")), targetType.trim().toUpperCase(Locale.ROOT)));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                preds.add(cb.or(
                        cb.like(cb.lower(root.get("summary")), pattern),
                        cb.like(cb.lower(root.get("actionType")), pattern),
                        cb.like(cb.lower(root.get("targetType")), pattern)
                ));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };

        Page<AdminActivityLog> result = auditLogRepository.findAll(
                spec,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"))
        );

        Set<Long> adminIds = result.getContent().stream()
                .map(AdminActivityLog::getAdminId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, User> admins = loadUsersByIds(adminIds);

        List<AdminGovernanceDtos.AdminActivityLogRowDto> rows = result.getContent().stream().map(log -> {
            User u = admins.get(log.getAdminId());
            return new AdminGovernanceDtos.AdminActivityLogRowDto(
                    log.getId(),
                    log.getAdminId(),
                    u != null ? u.getEmail() : "Admin #" + log.getAdminId(),
                    log.getActionType(),
                    log.getTargetType(),
                    log.getTargetId(),
                    log.getSummary(),
                    log.getCreatedAt()
            );
        }).toList();

        return new PropertyDtos.PagedResponse<>(
                rows, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages()
        );
    }

    // ── Module 11: Settings ──────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<AdminGovernanceDtos.SystemSettingDto> listSettings() {
        return settingRepository.findAll(Sort.by(Sort.Direction.ASC, "settingKey")).stream()
                .map(this::toSettingDto)
                .toList();
    }

    @Transactional
    public AdminGovernanceDtos.SystemSettingDto updateSetting(
            String key,
            Long actingAdminId,
            AdminGovernanceDtos.UpdateSystemSettingRequest request
    ) {
        User admin = requireActiveAdmin(actingAdminId);
        if (key == null || key.isBlank() || !SETTING_SPECS.containsKey(key.trim())) {
            throw new ApiExceptions.BadRequestException("Unknown or unsupported system setting key: " + key);
        }
        if (request == null || request.settingValue() == null || request.settingValue().isBlank()) {
            throw new ApiExceptions.BadRequestException("Setting value cannot be blank.");
        }

        String normalizedKey = key.trim();
        String rawValue = request.settingValue().trim();
        SettingSpec spec = SETTING_SPECS.get(normalizedKey);
        String validatedValue = validateSettingValue(normalizedKey, rawValue, spec);

        SystemSetting setting = settingRepository.findById(normalizedKey)
                .orElseGet(() -> new SystemSetting(normalizedKey, validatedValue));
        String previousValue = setting.getSettingValue();
        setting.setSettingValue(validatedValue);
        SystemSetting saved = settingRepository.save(setting);

        logAdminAction(
                admin.getId(),
                "SYSTEM_SETTING_UPDATED",
                "SYSTEM_SETTING",
                null,
                "Updated setting '" + normalizedKey + "' from '" + previousValue + "' to '" + validatedValue + "'."
        );

        return toSettingDto(saved);
    }

    private String validateSettingValue(String key, String value, SettingSpec spec) {
        if ("BOOLEAN".equals(spec.valueType())) {
            String lower = value.toLowerCase(Locale.ROOT);
            if (!"true".equals(lower) && !"false".equals(lower)) {
                throw new ApiExceptions.BadRequestException(key + " must be 'true' or 'false'.");
            }
            return lower;
        }
        try {
            long numeric = Long.parseLong(value);
            if (numeric < spec.min() || numeric > spec.max()) {
                throw new ApiExceptions.BadRequestException(
                        key + " must be between " + spec.min() + " and " + spec.max() + "."
                );
            }
            return Long.toString(numeric);
        } catch (NumberFormatException ex) {
            throw new ApiExceptions.BadRequestException(key + " must be a valid integer.");
        }
    }

    private AdminGovernanceDtos.SystemSettingDto toSettingDto(SystemSetting s) {
        SettingSpec spec = SETTING_SPECS.get(s.getSettingKey());
        return new AdminGovernanceDtos.SystemSettingDto(
                s.getSettingKey(),
                s.getSettingValue(),
                spec != null ? spec.description() : "Platform configuration parameter.",
                spec != null ? spec.valueType() : "TEXT",
                s.getUpdatedAt()
        );
    }

    private AdminGovernanceDtos.AdminUserRowDto toUserRow(User u) {
        return new AdminGovernanceDtos.AdminUserRowDto(
                u.getId(),
                u.getFullName(),
                u.getEmail(),
                u.getPhone(),
                u.getRole(),
                u.getStatus(),
                u.getCity(),
                u.isEmailVerified(),
                u.isPhoneVerified(),
                u.isMustChangePassword(),
                u.getCreatedAt(),
                u.getUpdatedAt()
        );
    }

    private User requireActiveAdmin(Long adminId) {
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ApiExceptions.ForbiddenOperationException("Administrator account not found."));
        if (!"ADMIN".equalsIgnoreCase(admin.getRole()) || !"ACTIVE".equalsIgnoreCase(admin.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Active administrator privileges required.");
        }
        return admin;
    }

    private User requireActivePortalActor(Long actorId) {
        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> new ApiExceptions.ForbiddenOperationException("Admin portal account not found."));
        boolean isPortalRole = "ADMIN".equalsIgnoreCase(actor.getRole())
                || "MODERATOR".equalsIgnoreCase(actor.getRole());
        if (!isPortalRole || !"ACTIVE".equalsIgnoreCase(actor.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Active administrator or moderator privileges required.");
        }
        return actor;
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

    private void notifyUser(Long userId, Long propertyId, String title, String body, String type) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setRelatedPropertyId(propertyId);
        n.setTitle(title);
        n.setBody(body);
        n.setType(type);
        n.setRead(false);
        notificationRepository.save(n);
    }

    private Map<Long, User> loadUsersByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, User> map = new HashMap<>();
        userRepository.findAllById(ids).forEach(u -> map.put(u.getId(), u));
        return map;
    }

    private Map<Long, Property> loadPropertiesByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Property> map = new HashMap<>();
        propertyRepository.findAllById(ids).forEach(p -> map.put(p.getId(), p));
        return map;
    }
}
