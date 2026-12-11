package com.outbroker.service;

import com.outbroker.common.ApiExceptions;
import com.outbroker.dto.PropertyDtos;
import com.outbroker.entity.AdminActivityLog;
import com.outbroker.entity.DocumentVerificationHistory;
import com.outbroker.entity.Notification;
import com.outbroker.entity.Property;
import com.outbroker.entity.PropertyAmenity;
import com.outbroker.entity.PropertyApprovalHistory;
import com.outbroker.entity.PropertyDocument;
import com.outbroker.entity.PropertyImage;
import com.outbroker.entity.User;
import com.outbroker.repository.AdminActivityLogRepository;
import com.outbroker.repository.DocumentVerificationHistoryRepository;
import com.outbroker.repository.GpsVerificationLogRepository;
import com.outbroker.repository.NotificationRepository;
import com.outbroker.repository.PropertyAmenityRepository;
import com.outbroker.repository.PropertyApprovalHistoryRepository;
import com.outbroker.repository.PropertyDocumentRepository;
import com.outbroker.repository.PropertyImageRepository;
import com.outbroker.repository.PropertyRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.repository.VerificationSubmissionRepository;
import com.outbroker.entity.VerificationSubmission;
import com.outbroker.security.JwtTokenProvider;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Authoritative server-side Property Approval Queue, Review, Document Verification,
 * and immutable Audit Trail service (C2).
 */
@Service
public class AdminPropertyApprovalService {

    private static final Set<String> REVIEWABLE_STATUSES = Set.of("PENDING_APPROVAL", "UNDER_REVIEW", "RESUBMITTED");
    private static final List<String> PENDING_DOC_STATUSES = List.of("PENDING", "PENDING_VERIFICATION");

    private final PropertyRepository propertyRepository;
    private final PropertyDocumentRepository documentRepository;
    private final PropertyImageRepository imageRepository;
    private final PropertyAmenityRepository amenityRepository;
    private final PropertyApprovalHistoryRepository approvalHistoryRepository;
    private final DocumentVerificationHistoryRepository docHistoryRepository;
    private final GpsVerificationLogRepository gpsLogRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final AdminActivityLogRepository auditLogRepository;
    private final VerificationSubmissionRepository verificationSubmissionRepository;

    public AdminPropertyApprovalService(
            PropertyRepository propertyRepository,
            PropertyDocumentRepository documentRepository,
            PropertyImageRepository imageRepository,
            PropertyAmenityRepository amenityRepository,
            PropertyApprovalHistoryRepository approvalHistoryRepository,
            DocumentVerificationHistoryRepository docHistoryRepository,
            GpsVerificationLogRepository gpsLogRepository,
            UserRepository userRepository,
            NotificationRepository notificationRepository,
            AdminActivityLogRepository auditLogRepository,
            VerificationSubmissionRepository verificationSubmissionRepository
    ) {
        this.propertyRepository = propertyRepository;
        this.documentRepository = documentRepository;
        this.imageRepository = imageRepository;
        this.amenityRepository = amenityRepository;
        this.approvalHistoryRepository = approvalHistoryRepository;
        this.docHistoryRepository = docHistoryRepository;
        this.gpsLogRepository = gpsLogRepository;
        this.userRepository = userRepository;
        this.notificationRepository = notificationRepository;
        this.auditLogRepository = auditLogRepository;
        this.verificationSubmissionRepository = verificationSubmissionRepository;
    }

    @Transactional(readOnly = true)
    public PropertyDtos.AdminDashboardSummaryResponse getDashboardSummary() {
        long totalProperties = propertyRepository.countByStatusNot("DELETED");
        long pendingApproval = propertyRepository.countByStatusIn(List.of("PENDING_APPROVAL", "RESUBMITTED"));
        long underReview = propertyRepository.countByStatus("UNDER_REVIEW");
        long approvedProperties = propertyRepository.countByStatus("APPROVED");
        long rejectedProperties = propertyRepository.countByStatus("REJECTED");
        long changesRequested = propertyRepository.countByStatus("CHANGES_REQUESTED");
        long docsPending = documentRepository.countByVerificationStatusIn(PENDING_DOC_STATUSES);
        long totalUsers = userRepository.count();

        PropertyDtos.PagedResponse<PropertyDtos.ApprovalQueueItemDto> preview = getApprovalQueue(
                null, "PENDING_APPROVAL", null, null, null, null, null, null, "oldest", 0, 5
        );

        return new PropertyDtos.AdminDashboardSummaryResponse(
                totalProperties,
                pendingApproval,
                underReview,
                approvedProperties,
                rejectedProperties,
                changesRequested,
                docsPending,
                totalUsers,
                preview.content()
        );
    }

    @Transactional(readOnly = true)
    public PropertyDtos.PagedResponse<PropertyDtos.ApprovalQueueItemDto> getApprovalQueue(
            String search,
            String status,
            String propertyType,
            String documentStatus,
            Long assignedAdminId,
            Integer minWaitingHours,
            Instant submittedFrom,
            Instant submittedTo,
            String sortBy,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));

        Sort sort = resolveSort(sortBy);
        Pageable pageable = PageRequest.of(safePage, safeSize, sort);

        // Pre-resolve matching owner IDs if search query is present (parameterized, no SQL concat)
        Set<Long> matchingOwnerIds = Set.of();
        Long exactPropertyId = null;
        if (search != null && !search.isBlank()) {
            String trimmed = search.trim();
            try {
                exactPropertyId = Long.parseLong(trimmed.replaceFirst("(?i)^PROP-", ""));
            } catch (NumberFormatException ignored) {
                // Non-numeric search
            }
            String qLower = trimmed.toLowerCase(Locale.ROOT);
            matchingOwnerIds = userRepository.findAll().stream()
                    .filter(u -> u.getFullName().toLowerCase(Locale.ROOT).contains(qLower)
                            || u.getEmail().toLowerCase(Locale.ROOT).contains(qLower))
                    .map(User::getId)
                    .collect(Collectors.toSet());
        }

        final Long targetPropId = exactPropertyId;
        final Set<Long> ownerIds = matchingOwnerIds;

        Specification<Property> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
                String normStatus = status.trim().toUpperCase(Locale.ROOT);
                if ("PENDING_APPROVAL".equals(normStatus)) {
                    predicates.add(root.get("status").in(List.of("PENDING_APPROVAL", "RESUBMITTED")));
                } else {
                    predicates.add(cb.equal(root.get("status"), normStatus));
                }
            } else {
                // Exclude soft-deleted tombstones from active views unless explicitly filtered by status=DELETED
                predicates.add(cb.notEqual(root.get("status"), "DELETED"));
            }

            if (propertyType != null && !propertyType.isBlank() && !"ALL".equalsIgnoreCase(propertyType)) {
                predicates.add(cb.equal(cb.upper(root.get("propertyType")), propertyType.trim().toUpperCase(Locale.ROOT)));
            }

            if (assignedAdminId != null) {
                predicates.add(cb.equal(root.get("assignedAdminId"), assignedAdminId));
            }

            if (minWaitingHours != null && minWaitingHours > 0) {
                Instant threshold = Instant.now().minus(minWaitingHours, ChronoUnit.HOURS);
                predicates.add(cb.lessThanOrEqualTo(root.get("submittedAt"), threshold));
            }

            if (submittedFrom != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("submittedAt"), submittedFrom));
            }
            if (submittedTo != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("submittedAt"), submittedTo));
            }

            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                List<Predicate> orPreds = new ArrayList<>();
                orPreds.add(cb.like(cb.lower(root.get("title")), pattern));
                orPreds.add(cb.like(cb.lower(root.get("city")), pattern));
                orPreds.add(cb.like(cb.lower(root.get("locality")), pattern));
                orPreds.add(cb.like(cb.lower(root.get("state")), pattern));
                if (targetPropId != null) {
                    orPreds.add(cb.equal(root.get("id"), targetPropId));
                }
                if (!ownerIds.isEmpty()) {
                    orPreds.add(root.get("ownerId").in(ownerIds));
                }
                predicates.add(cb.or(orPreds.toArray(new Predicate[0])));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Property> resultPage = propertyRepository.findAll(spec, pageable);
        List<Property> props = resultPage.getContent();
        List<PropertyDtos.ApprovalQueueItemDto> items = mapQueueItems(props);

        if (documentStatus != null && !documentStatus.isBlank() && !"ALL".equalsIgnoreCase(documentStatus)) {
            String wantedDocStatus = documentStatus.trim().toUpperCase(Locale.ROOT);
            items = items.stream()
                    .filter(item -> wantedDocStatus.equals(item.documentSummaryStatus()))
                    .toList();
        }

        return new PropertyDtos.PagedResponse<>(
                items,
                resultPage.getNumber(),
                resultPage.getSize(),
                resultPage.getTotalElements(),
                resultPage.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public PropertyDtos.PropertyReviewDetailDto getPropertyReviewDetail(Long propertyId) {
        Property property = requireProperty(propertyId);
        User submitter = userRepository.findById(property.getOwnerId())
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property submitter not found."));
        User assignedAdmin = property.getAssignedAdminId() != null
                ? userRepository.findById(property.getAssignedAdminId()).orElse(null)
                : null;

        List<String> amenities = amenityRepository.findByPropertyId(propertyId).stream()
                .map(PropertyAmenity::getAmenity)
                .toList();

        List<PropertyDtos.PropertyImageDto> images = imageRepository.findByPropertyIdOrderBySortOrderAscIdAsc(propertyId)
                .stream()
                .map(img -> new PropertyDtos.PropertyImageDto(
                        img.getId(), PropertyImageService.toPublicOrAuthUrl(img), img.isCover(),
                        img.getSortOrder(), img.getVerificationStatus(), img.getCreatedAt()
                ))
                .toList();

        List<PropertyDocument> docs = documentRepository.findByPropertyIdOrderByUploadedAtDesc(propertyId);
        Map<Long, User> userCache = loadUsersByIds(collectUserIdsForDocs(docs));

        List<PropertyDtos.PropertyDocumentDto> docDtos = docs.stream()
                .map(doc -> toDocumentDto(doc, userCache))
                .toList();

        List<PropertyDtos.ApprovalHistoryEntryDto> history = approvalHistoryRepository
                .findByPropertyIdOrderByCreatedAtDesc(propertyId)
                .stream()
                .map(h -> new PropertyDtos.ApprovalHistoryEntryDto(
                        h.getId(), h.getPropertyId(), h.getAdminId(), h.getAdminEmail(),
                        h.getActionType(), h.getPreviousStatus(), h.getNewStatus(),
                        h.getDecisionNote(), h.getCreatedAt()
                ))
                .toList();

        List<PropertyDtos.DocumentVerificationHistoryDto> docHistory = docHistoryRepository
                .findByPropertyIdOrderByCreatedAtDesc(propertyId)
                .stream()
                .map(dh -> new PropertyDtos.DocumentVerificationHistoryDto(
                        dh.getId(), dh.getDocumentId(), dh.getAdminId(), dh.getAdminEmail(),
                        dh.getPreviousStatus(), dh.getNewStatus(), dh.getReason(),
                        dh.getRemarks(), dh.getCreatedAt()
                ))
                .toList();

        PropertyDtos.SubmitterInfoDto submitterDto = new PropertyDtos.SubmitterInfoDto(
                submitter.getId(),
                submitter.getFullName(),
                submitter.getEmail(),
                submitter.getPhone(),
                submitter.getRole(),
                submitter.getStatus(),
                submitter.getCity(),
                submitter.isEmailVerified(),
                submitter.isPhoneVerified()
        );

        List<PropertyDtos.GpsLogEntryDto> gpsLogs = gpsLogRepository
                .findByPropertyIdOrderByCreatedAtDesc(propertyId)
                .stream()
                .map(g -> new PropertyDtos.GpsLogEntryDto(
                        g.getId(), g.getPropertyId(), g.getUserId(),
                        g.getCapturedLat(), g.getCapturedLng(), g.getDistanceMeters(),
                        g.getGeofenceRadiusMeters(), g.getAccuracyMeters(),
                        g.isMockDetected(), g.getResult(), g.getReason(), g.getCreatedAt()
                ))
                .toList();

        return new PropertyDtos.PropertyReviewDetailDto(
                toPropertySummary(property),
                amenities,
                images,
                submitterDto,
                assignedAdmin != null ? assignedAdmin.getId() : null,
                assignedAdmin != null ? assignedAdmin.getFullName() : null,
                property.getReviewStartedAt(),
                property.getReviewedAt(),
                property.getRejectedAt(),
                property.getChangesRequestedAt(),
                property.getResubmittedAt(),
                docDtos,
                history,
                docHistory,
                gpsLogs
        );
    }

    @Transactional
    public PropertyDtos.PropertyReviewDetailDto startReview(Long propertyId, Long adminId, Long expectedVersion) {
        User admin = requireActivePortalActor(adminId);
        Property property = requireProperty(propertyId);
        verifyExpectedVersion(property, expectedVersion);

        String previousStatus = property.getStatus();
        if (!Set.of("PENDING_APPROVAL", "RESUBMITTED", "UNDER_REVIEW").contains(previousStatus)) {
            throw new ApiExceptions.ConflictException(
                    "Only PENDING_APPROVAL or RESUBMITTED properties can enter UNDER_REVIEW (current: " + previousStatus + ")."
            );
        }

        if (!"UNDER_REVIEW".equals(previousStatus)) {
            property.setStatus("UNDER_REVIEW");
            if (property.getReviewStartedAt() == null) {
                property.setReviewStartedAt(Instant.now());
            }
            if (property.getAssignedAdminId() == null) {
                property.setAssignedAdminId(admin.getId());
            }
            propertyRepository.saveAndFlush(property);

            recordApprovalHistory(property.getId(), admin, "REVIEW_STARTED", previousStatus, "UNDER_REVIEW",
                    "Administrator started reviewing property submission and verification documents.");
            logAdminAction(admin.getId(), "PROPERTY_REVIEW_STARTED", "PROPERTY", property.getId(),
                    "Started review for property #" + property.getId() + " (" + property.getTitle() + ").");
            notifySubmitter(property.getOwnerId(), property.getId(), "Property Under Review",
                    "Your listing \"" + property.getTitle() + "\" is now under review by an OUTBROKER administrator.",
                    "SYSTEM");
        }

        return getPropertyReviewDetail(property.getId());
    }

    @Transactional
    public PropertyDtos.PropertyReviewDetailDto assignAdmin(
            Long propertyId,
            Long actingAdminId,
            PropertyDtos.AssignAdminRequest request
    ) {
        User actingAdmin = requireActivePortalActor(actingAdminId);
        Long targetAdminId = request != null && request.adminId() != null ? request.adminId() : actingAdminId;
        User targetAdmin = requireActivePortalActor(targetAdminId);

        Property property = requireProperty(propertyId);
        verifyExpectedVersion(property, request != null ? request.expectedVersion() : null);

        property.setAssignedAdminId(targetAdmin.getId());
        propertyRepository.saveAndFlush(property);

        recordApprovalHistory(property.getId(), actingAdmin, "ADMIN_ASSIGNED", property.getStatus(), property.getStatus(),
                "Assigned review responsibility to " + targetAdmin.getFullName() + " (" + targetAdmin.getEmail() + ").");
        logAdminAction(actingAdmin.getId(), "PROPERTY_ASSIGNED", "PROPERTY", property.getId(),
                "Assigned property #" + property.getId() + " to admin " + targetAdmin.getEmail());

        return getPropertyReviewDetail(property.getId());
    }

    @Transactional
    public PropertyDtos.PropertyReviewDetailDto approveProperty(
            Long propertyId,
            Long adminId,
            PropertyDtos.AdminDecisionRequest request
    ) {
        User admin = requireActiveAdmin(adminId);
        Property property = requireProperty(propertyId);
        verifyExpectedVersion(property, request != null ? request.expectedVersion() : null);

        String previousStatus = property.getStatus();
        if (!REVIEWABLE_STATUSES.contains(previousStatus)) {
            throw new ApiExceptions.ConflictException(
                    "Property cannot be approved from status " + previousStatus + "."
            );
        }

        boolean hasApprovedVerification = verificationSubmissionRepository.existsByPropertyIdAndStatus(
                property.getId(), VerificationSubmission.STATUS_APPROVED
        );
        if (!property.isLocationVerified() || !hasApprovedVerification) {
            throw new ApiExceptions.ConflictException(
                    "Property cannot be approved until a live photo and GPS verification submission has been approved by the Administrator."
            );
        }

        Instant now = Instant.now();
        String note = (request != null && request.note() != null && !request.note().isBlank())
                ? request.note().trim()
                : "Approved after verifying listing details and compliance.";

        property.setStatus("APPROVED");
        property.setVerifiedBadge(true);
        property.setRejectionReason(null);
        property.setReviewedByAdminId(admin.getId());
        if (property.getAssignedAdminId() == null) {
            property.setAssignedAdminId(admin.getId());
        }
        property.setReviewedAt(now);
        property.setApprovedAt(now);
        propertyRepository.saveAndFlush(property);

        recordApprovalHistory(property.getId(), admin, "APPROVED", previousStatus, "APPROVED", note);
        logAdminAction(admin.getId(), "PROPERTY_APPROVED", "PROPERTY", property.getId(),
                "Approved property #" + property.getId() + " (" + property.getTitle() + "). Note: " + note);
        notifySubmitter(property.getOwnerId(), property.getId(), "Property Approved & Live",
                "Your listing \"" + property.getTitle() + "\" has been approved and is now visible to Tenants and Buyers.",
                "APPROVAL");

        return getPropertyReviewDetail(property.getId());
    }

    @Transactional
    public PropertyDtos.PropertyReviewDetailDto rejectProperty(
            Long propertyId,
            Long adminId,
            PropertyDtos.AdminDecisionRequest request
    ) {
        User admin = requireActiveAdmin(adminId);
        if (request == null || request.note() == null || request.note().trim().length() < 5) {
            throw new ApiExceptions.BadRequestException("A detailed rejection reason (min 5 characters) is mandatory.");
        }

        Property property = requireProperty(propertyId);
        verifyExpectedVersion(property, request.expectedVersion());

        String previousStatus = property.getStatus();
        if (!REVIEWABLE_STATUSES.contains(previousStatus) && !"APPROVED".equals(previousStatus)) {
            throw new ApiExceptions.ConflictException(
                    "Property cannot be rejected from status " + previousStatus + "."
            );
        }

        Instant now = Instant.now();
        String reason = request.note().trim();

        property.setStatus("REJECTED");
        property.setVerifiedBadge(false);
        property.setRejectionReason(reason);
        property.setReviewedByAdminId(admin.getId());
        if (property.getAssignedAdminId() == null) {
            property.setAssignedAdminId(admin.getId());
        }
        property.setReviewedAt(now);
        property.setRejectedAt(now);
        propertyRepository.saveAndFlush(property);

        recordApprovalHistory(property.getId(), admin, "REJECTED", previousStatus, "REJECTED", reason);
        logAdminAction(admin.getId(), "PROPERTY_REJECTED", "PROPERTY", property.getId(),
                "Rejected property #" + property.getId() + ". Reason: " + reason);
        notifySubmitter(property.getOwnerId(), property.getId(), "Property Listing Rejected",
                "Your listing \"" + property.getTitle() + "\" was rejected. Reason: " + reason,
                "REJECTION");

        return getPropertyReviewDetail(property.getId());
    }

    @Transactional
    public PropertyDtos.PropertyReviewDetailDto requestChanges(
            Long propertyId,
            Long adminId,
            PropertyDtos.AdminDecisionRequest request
    ) {
        User admin = requireActiveAdmin(adminId);
        if (request == null || request.note() == null || request.note().trim().length() < 5) {
            throw new ApiExceptions.BadRequestException("Admin remarks describing required changes (min 5 characters) are mandatory.");
        }

        Property property = requireProperty(propertyId);
        verifyExpectedVersion(property, request.expectedVersion());

        String previousStatus = property.getStatus();
        if (!REVIEWABLE_STATUSES.contains(previousStatus)) {
            throw new ApiExceptions.ConflictException(
                    "Changes can only be requested from PENDING_APPROVAL, UNDER_REVIEW, or RESUBMITTED status."
            );
        }

        Instant now = Instant.now();
        String remarks = request.note().trim();

        property.setStatus("CHANGES_REQUESTED");
        property.setVerifiedBadge(false);
        property.setRejectionReason(remarks);
        property.setReviewedByAdminId(admin.getId());
        if (property.getAssignedAdminId() == null) {
            property.setAssignedAdminId(admin.getId());
        }
        property.setReviewedAt(now);
        property.setChangesRequestedAt(now);
        propertyRepository.saveAndFlush(property);

        recordApprovalHistory(property.getId(), admin, "CHANGES_REQUESTED", previousStatus, "CHANGES_REQUESTED", remarks);
        logAdminAction(admin.getId(), "PROPERTY_CHANGES_REQUESTED", "PROPERTY", property.getId(),
                "Requested changes on property #" + property.getId() + ". Remarks: " + remarks);
        notifySubmitter(property.getOwnerId(), property.getId(), "Changes Requested on Your Listing",
                "Please update \"" + property.getTitle() + "\" and resubmit. Admin remarks: " + remarks,
                "CHANGES_REQUESTED");

        return getPropertyReviewDetail(property.getId());
    }

    @Transactional
    public PropertyDtos.PropertyReviewDetailDto suspendProperty(
            Long propertyId,
            Long adminId,
            PropertyDtos.AdminDecisionRequest request
    ) {
        User admin = requireActivePortalActor(adminId);
        if (request == null || request.note() == null || request.note().trim().length() < 5) {
            throw new ApiExceptions.BadRequestException("A suspension reason (min 5 characters) is mandatory.");
        }
        Property property = requireProperty(propertyId);
        verifyExpectedVersion(property, request.expectedVersion());

        String previousStatus = property.getStatus();
        if ("DELETED".equalsIgnoreCase(previousStatus)) {
            throw new ApiExceptions.ConflictException("Soft-deleted properties cannot be suspended.");
        }

        String reason = request.note().trim();
        property.setStatus("SUSPENDED");
        property.setVerifiedBadge(false);
        property.setRejectionReason(reason);
        property.setReviewedByAdminId(admin.getId());
        property.setReviewedAt(Instant.now());
        propertyRepository.saveAndFlush(property);

        recordApprovalHistory(property.getId(), admin, "SUSPENDED", previousStatus, "SUSPENDED", reason);
        logAdminAction(admin.getId(), "PROPERTY_SUSPENDED", "PROPERTY", property.getId(),
                "Suspended property #" + property.getId() + " (" + property.getTitle() + "). Reason: " + reason);
        notifySubmitter(property.getOwnerId(), property.getId(), "Property Listing Suspended",
                "Your listing \"" + property.getTitle() + "\" has been suspended by an administrator. Reason: " + reason,
                "SYSTEM");

        return getPropertyReviewDetail(property.getId());
    }

    @Transactional
    public PropertyDtos.PropertyReviewDetailDto reactivateProperty(
            Long propertyId,
            Long adminId,
            PropertyDtos.AdminDecisionRequest request
    ) {
        User admin = requireActivePortalActor(adminId);
        Property property = requireProperty(propertyId);
        verifyExpectedVersion(property, request != null ? request.expectedVersion() : null);

        String previousStatus = property.getStatus();
        if (!Set.of("SUSPENDED", "DEACTIVATED").contains(previousStatus)) {
            throw new ApiExceptions.ConflictException(
                    "Only SUSPENDED or DEACTIVATED properties can be reactivated (current: " + previousStatus + ")."
            );
        }

        String note = (request != null && request.note() != null && !request.note().isBlank())
                ? request.note().trim()
                : "Reactivated into PENDING_APPROVAL queue for administrator re-verification.";

        property.setStatus("PENDING_APPROVAL");
        property.setVerifiedBadge(false);
        property.setRejectionReason(null);
        property.setReviewedByAdminId(admin.getId());
        property.setReviewedAt(Instant.now());
        propertyRepository.saveAndFlush(property);

        recordApprovalHistory(property.getId(), admin, "REACTIVATED", previousStatus, "PENDING_APPROVAL", note);
        logAdminAction(admin.getId(), "PROPERTY_REACTIVATED", "PROPERTY", property.getId(),
                "Reactivated property #" + property.getId() + " into PENDING_APPROVAL. Note: " + note);
        notifySubmitter(property.getOwnerId(), property.getId(), "Property Reactivated for Review",
                "Your listing \"" + property.getTitle() + "\" has been moved back to Pending Approval for review.",
                "SYSTEM");

        return getPropertyReviewDetail(property.getId());
    }

    /**
     * Soft-deletes (tombstones) a property listing instead of issuing SQL DELETE.
     * Preserves immutable approval history, document verification history, GPS logs,
     * and admin activity logs in compliance with audit retention rules.
     */
    @Transactional
    public PropertyDtos.PropertyReviewDetailDto softDeleteProperty(
            Long propertyId,
            Long adminId,
            PropertyDtos.AdminDecisionRequest request
    ) {
        User admin = requireActivePortalActor(adminId);
        if (request == null || request.note() == null || request.note().trim().length() < 5) {
            throw new ApiExceptions.BadRequestException("A deletion/archival reason (min 5 characters) is mandatory.");
        }
        Property property = requireProperty(propertyId);
        verifyExpectedVersion(property, request.expectedVersion());

        String previousStatus = property.getStatus();
        if ("DELETED".equalsIgnoreCase(previousStatus)) {
            return getPropertyReviewDetail(property.getId());
        }

        String reason = request.note().trim();
        Instant now = Instant.now();
        property.setStatus("DELETED");
        property.setVerifiedBadge(false);
        property.setRejectionReason(reason);
        property.setDeletedAt(now);
        property.setDeletedByAdminId(admin.getId());
        property.setDeletionReason(reason);
        property.setReviewedByAdminId(admin.getId());
        property.setReviewedAt(now);
        propertyRepository.saveAndFlush(property);

        recordApprovalHistory(property.getId(), admin, "SOFT_DELETED", previousStatus, "DELETED",
                "Soft-deleted (tombstoned) by admin. Audit & verification records preserved. Reason: " + reason);
        logAdminAction(admin.getId(), "PROPERTY_SOFT_DELETED", "PROPERTY", property.getId(),
                "Soft-deleted property #" + property.getId() + " (" + property.getTitle()
                        + "). Audit & document history preserved. Reason: " + reason);
        notifySubmitter(property.getOwnerId(), property.getId(), "Property Listing Removed",
                "Your listing \"" + property.getTitle() + "\" has been archived/removed by an administrator. Reason: " + reason,
                "SYSTEM");

        return getPropertyReviewDetail(property.getId());
    }

    @Transactional
    public PropertyDtos.PropertyDocumentDto updateDocumentStatus(
            Long documentId,
            Long adminId,
            String targetStatus,
            PropertyDtos.DocumentDecisionRequest request
    ) {
        User admin = requireActiveAdmin(adminId);
        PropertyDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property document not found."));

        String reason = request != null && request.reason() != null ? request.reason().trim() : null;
        String remarks = request != null && request.remarks() != null ? request.remarks().trim() : null;

        if (("REJECTED".equals(targetStatus) || "RESUBMISSION_REQUIRED".equals(targetStatus))
                && (reason == null || reason.length() < 5)) {
            throw new ApiExceptions.BadRequestException(
                    "A reason (min 5 characters) is mandatory when rejecting a document or requesting resubmission."
            );
        }

        String previousStatus = doc.getVerificationStatus();
        doc.setVerificationStatus(targetStatus);
        doc.setVerifiedByAdminId(admin.getId());
        doc.setVerifiedAt(Instant.now());
        doc.setRejectionReason("VERIFIED".equals(targetStatus) ? null : reason);
        doc.setAdminNote(remarks != null && !remarks.isBlank() ? remarks : reason);
        PropertyDocument saved = documentRepository.save(doc);

        DocumentVerificationHistory dvh = new DocumentVerificationHistory();
        dvh.setDocumentId(saved.getId());
        dvh.setPropertyId(saved.getPropertyId());
        dvh.setAdminId(admin.getId());
        dvh.setAdminEmail(admin.getEmail());
        dvh.setPreviousStatus(previousStatus);
        dvh.setNewStatus(targetStatus);
        dvh.setReason(reason);
        dvh.setRemarks(saved.getAdminNote());
        docHistoryRepository.save(dvh);

        logAdminAction(admin.getId(), "DOCUMENT_" + targetStatus, "PROPERTY_DOCUMENT", saved.getId(),
                "Updated document #" + saved.getId() + " (" + saved.getFileName() + ") from "
                        + previousStatus + " to " + targetStatus + ".");

        if ("REJECTED".equals(targetStatus) || "RESUBMISSION_REQUIRED".equals(targetStatus)) {
            notifySubmitter(saved.getUploaderId(), saved.getPropertyId(),
                    "Document Action Required: " + saved.getFileName(),
                    "Document verification status changed to " + targetStatus + ". Reason: " + reason,
                    "DOCUMENT_VERIFICATION");
        } else if ("VERIFIED".equals(targetStatus)) {
            notifySubmitter(saved.getUploaderId(), saved.getPropertyId(),
                    "Document Verified: " + saved.getFileName(),
                    "Your uploaded document \"" + saved.getFileName() + "\" has been verified by an administrator.",
                    "DOCUMENT_VERIFICATION");
        }

        Map<Long, User> userCache = loadUsersByIds(Set.of(saved.getUploaderId(), admin.getId()));
        return toDocumentDto(saved, userCache);
    }

    @Transactional(readOnly = true)
    public PropertyDtos.SignedDocumentAccessDto generateSignedDocumentAccess(Long documentId, Long adminId) {
        User admin = requireActivePortalActor(adminId);
        PropertyDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property document not found."));

        // Never return raw public bucket URLs; generate short-lived signed access reference (5-minute TTL)
        Instant expiresAt = Instant.now().plus(5, ChronoUnit.MINUTES);
        String sig = JwtTokenProvider.sha256Hex(
                doc.getId() + ":" + doc.getStorageObjectKey() + ":" + admin.getId() + ":" + expiresAt.getEpochSecond()
        ).substring(0, 32);

        String signedPath = "/api/v1/admin/documents/" + doc.getId()
                + "/content?exp=" + expiresAt.getEpochSecond() + "&sig=" + sig;

        return new PropertyDtos.SignedDocumentAccessDto(
                doc.getId(),
                doc.getFileName(),
                doc.getMimeType(),
                signedPath,
                expiresAt
        );
    }

    @Transactional(readOnly = true)
    public List<PropertyDtos.ApprovalHistoryEntryDto> getApprovalHistory(Long propertyId) {
        requireProperty(propertyId);
        return approvalHistoryRepository.findByPropertyIdOrderByCreatedAtDesc(propertyId).stream()
                .map(h -> new PropertyDtos.ApprovalHistoryEntryDto(
                        h.getId(), h.getPropertyId(), h.getAdminId(), h.getAdminEmail(),
                        h.getActionType(), h.getPreviousStatus(), h.getNewStatus(),
                        h.getDecisionNote(), h.getCreatedAt()
                ))
                .toList();
    }

    private List<PropertyDtos.ApprovalQueueItemDto> mapQueueItems(List<Property> properties) {
        if (properties.isEmpty()) {
            return List.of();
        }
        List<Long> propertyIds = properties.stream().map(Property::getId).toList();
        Set<Long> userIds = properties.stream()
                .flatMap(p -> java.util.stream.Stream.of(p.getOwnerId(), p.getAssignedAdminId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<Long, User> users = loadUsersByIds(userIds);
        Map<Long, List<PropertyDocument>> docsByProp = documentRepository.findByPropertyIdIn(propertyIds)
                .stream().collect(Collectors.groupingBy(PropertyDocument::getPropertyId));
        Map<Long, List<PropertyImage>> imgsByProp = imageRepository.findByPropertyIdIn(propertyIds)
                .stream().collect(Collectors.groupingBy(PropertyImage::getPropertyId));

        return properties.stream().map(p -> {
            User owner = users.get(p.getOwnerId());
            User assigned = p.getAssignedAdminId() != null ? users.get(p.getAssignedAdminId()) : null;
            List<PropertyDocument> docs = docsByProp.getOrDefault(p.getId(), List.of());
            int verifiedCount = (int) docs.stream()
                    .filter(d -> "VERIFIED".equalsIgnoreCase(d.getVerificationStatus())
                            || "APPROVED".equalsIgnoreCase(d.getVerificationStatus()))
                    .count();
            int rejectedCount = (int) docs.stream()
                    .filter(d -> "REJECTED".equalsIgnoreCase(d.getVerificationStatus())
                            || "RESUBMISSION_REQUIRED".equalsIgnoreCase(d.getVerificationStatus()))
                    .count();
            int pendingCount = docs.size() - verifiedCount - rejectedCount;

            String docSummary;
            if (docs.isEmpty()) {
                docSummary = "NOT_SUBMITTED";
            } else if (rejectedCount > 0) {
                docSummary = "REJECTED";
            } else if (pendingCount > 0) {
                docSummary = "PENDING_VERIFICATION";
            } else {
                docSummary = "VERIFIED";
            }

            return new PropertyDtos.ApprovalQueueItemDto(
                    p.getId(),
                    p.getTitle(),
                    owner != null ? owner.getFullName() : "User #" + p.getOwnerId(),
                    p.getOwnerId(),
                    owner != null ? owner.getRole() : "OWNER",
                    p.getPropertyType(),
                    p.getPurpose(),
                    p.getPriceAmount(),
                    p.getLocality(),
                    p.getCity(),
                    p.getState(),
                    p.getSubmittedAt(),
                    p.getUpdatedAt(),
                    p.getResubmittedAt(),
                    p.getSubmissionCount(),
                    docs.size(),
                    verifiedCount,
                    pendingCount,
                    rejectedCount,
                    docSummary,
                    imgsByProp.getOrDefault(p.getId(), List.of()).size(),
                    p.getStatus(),
                    p.getAssignedAdminId(),
                    assigned != null ? assigned.getFullName() : null,
                    p.getVersion()
            );
        }).toList();
    }

    private Sort resolveSort(String sortBy) {
        if (sortBy == null || sortBy.isBlank()) {
            return Sort.by(Sort.Direction.ASC, "submittedAt");
        }
        return switch (sortBy.trim().toLowerCase(Locale.ROOT)) {
            case "newest" -> Sort.by(Sort.Direction.DESC, "submittedAt");
            case "recently_updated" -> Sort.by(Sort.Direction.DESC, "updatedAt");
            case "oldest", "longest_waiting" -> Sort.by(Sort.Direction.ASC, "submittedAt");
            default -> Sort.by(Sort.Direction.ASC, "submittedAt");
        };
    }

    private Property requireProperty(Long propertyId) {
        return propertyRepository.findById(propertyId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property #" + propertyId + " not found."));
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

    private void verifyExpectedVersion(Property property, Long expectedVersion) {
        if (expectedVersion != null && !Objects.equals(property.getVersion(), expectedVersion)) {
            throw new ApiExceptions.ConflictException(
                    "This property was updated concurrently by another action. Please refresh to view the latest status."
            );
        }
    }

    private void recordApprovalHistory(
            Long propertyId,
            User admin,
            String actionType,
            String previousStatus,
            String newStatus,
            String note
    ) {
        PropertyApprovalHistory entry = new PropertyApprovalHistory();
        entry.setPropertyId(propertyId);
        entry.setAdminId(admin.getId());
        entry.setAdminEmail(admin.getEmail());
        entry.setActionType(actionType);
        entry.setPreviousStatus(previousStatus);
        entry.setNewStatus(newStatus);
        entry.setDecisionNote(note);
        approvalHistoryRepository.save(entry);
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

    private void notifySubmitter(Long userId, Long propertyId, String title, String body, String type) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setRelatedPropertyId(propertyId);
        n.setTitle(title);
        n.setBody(body);
        n.setType(type);
        n.setRead(false);
        notificationRepository.save(n);
    }

    private Set<Long> collectUserIdsForDocs(List<PropertyDocument> docs) {
        return docs.stream()
                .flatMap(d -> java.util.stream.Stream.of(d.getUploaderId(), d.getVerifiedByAdminId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private Map<Long, User> loadUsersByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, User> map = new HashMap<>();
        userRepository.findAllById(ids).forEach(u -> map.put(u.getId(), u));
        return map;
    }

    private PropertyDtos.PropertyDocumentDto toDocumentDto(PropertyDocument doc, Map<Long, User> users) {
        User uploader = users.get(doc.getUploaderId());
        User verifier = doc.getVerifiedByAdminId() != null ? users.get(doc.getVerifiedByAdminId()) : null;
        return new PropertyDtos.PropertyDocumentDto(
                doc.getId(),
                doc.getPropertyId(),
                doc.getDocumentType(),
                doc.getFileName(),
                doc.getMimeType(),
                doc.getFileSizeBytes(),
                doc.getUploaderId(),
                uploader != null ? uploader.getFullName() : "User #" + doc.getUploaderId(),
                doc.getUploadedAt(),
                doc.getVerificationStatus(),
                doc.getVerifiedByAdminId(),
                verifier != null ? verifier.getFullName() : null,
                doc.getVerifiedAt(),
                doc.getRejectionReason(),
                doc.getAdminNote()
        );
    }

    public static PropertyDtos.PropertySummaryDto toPropertySummary(Property p) {
        return toPropertySummary(p, List.of());
    }

    public static PropertyDtos.PropertySummaryDto toPropertySummary(Property p, List<String> imageUrls) {
        return new PropertyDtos.PropertySummaryDto(
                p.getId(),
                p.getOwnerId(),
                p.getTitle(),
                p.getDescription(),
                p.getPurpose(),
                p.getPropertyType(),
                p.getPriceAmount(),
                p.getDepositAmount(),
                p.getBhk(),
                p.getBathrooms(),
                p.getAreaSqft(),
                p.getFurnishing(),
                p.getCity(),
                p.getState(),
                p.getLocality(),
                p.getAddress(),
                p.getLatitude(),
                p.getLongitude(),
                p.getStatus(),
                p.isVerifiedBadge(),
                p.isLocationVerified(),
                p.getRejectionReason(),
                p.getSubmittedAt(),
                p.getUpdatedAt(),
                p.getApprovedAt(),
                p.getSubmissionCount(),
                p.getVersion(),
                p.getClientSubmissionId(),
                p.getDeletedAt(),
                p.getDeletionReason(),
                imageUrls != null ? imageUrls : List.of()
        );
    }
}
