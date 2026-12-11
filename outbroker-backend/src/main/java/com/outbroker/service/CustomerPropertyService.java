package com.outbroker.service;

import com.outbroker.common.ApiExceptions;
import com.outbroker.dto.PropertyDtos;
import com.outbroker.entity.Property;
import com.outbroker.entity.PropertyAmenity;
import com.outbroker.entity.PropertyApprovalHistory;
import com.outbroker.entity.PropertyLocationHistory;
import com.outbroker.entity.PropertyReport;
import com.outbroker.entity.User;
import com.outbroker.entity.UserRole;
import com.outbroker.entity.VerificationAuditHistory;
import com.outbroker.entity.PropertyImage;
import com.outbroker.repository.PropertyAmenityRepository;
import com.outbroker.repository.PropertyApprovalHistoryRepository;
import com.outbroker.repository.PropertyImageRepository;
import com.outbroker.repository.PropertyLocationHistoryRepository;
import com.outbroker.repository.PropertyReportRepository;
import com.outbroker.repository.PropertyRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.repository.VerificationAuditHistoryRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Authoritative Customer Property Service (C2).
 * - Always assigns PENDING_APPROVAL and server-side UTC submitted_at on submission.
 * - Deduplicates offline retry submissions via (owner_id, client_submission_id).
 * - Preserves original submitted_at across edits; resets location_verified and logs property_location_history
 *   whenever coordinates change, requiring a fresh CameraX + Admin-approved verification.
 * - Soft-deletes listings so audit/approval/document history is never destroyed.
 * - Restricts public customer search strictly to server-APPROVED listings.
 */
@Service
public class CustomerPropertyService {

    private static final double COORDINATE_CHANGE_EPSILON = 1e-6;

    private final PropertyRepository propertyRepository;
    private final PropertyAmenityRepository amenityRepository;
    private final PropertyApprovalHistoryRepository approvalHistoryRepository;
    private final PropertyLocationHistoryRepository locationHistoryRepository;
    private final VerificationAuditHistoryRepository verificationAuditHistoryRepository;
    private final PropertyReportRepository propertyReportRepository;
    private final UserRepository userRepository;
    private final PropertyImageRepository propertyImageRepository;

    public CustomerPropertyService(
            PropertyRepository propertyRepository,
            PropertyAmenityRepository amenityRepository,
            PropertyApprovalHistoryRepository approvalHistoryRepository,
            PropertyLocationHistoryRepository locationHistoryRepository,
            VerificationAuditHistoryRepository verificationAuditHistoryRepository,
            PropertyReportRepository propertyReportRepository,
            UserRepository userRepository
    ) {
        this(propertyRepository, amenityRepository, approvalHistoryRepository, locationHistoryRepository,
                verificationAuditHistoryRepository, propertyReportRepository, userRepository, null);
    }

    @Autowired
    public CustomerPropertyService(
            PropertyRepository propertyRepository,
            PropertyAmenityRepository amenityRepository,
            PropertyApprovalHistoryRepository approvalHistoryRepository,
            PropertyLocationHistoryRepository locationHistoryRepository,
            VerificationAuditHistoryRepository verificationAuditHistoryRepository,
            PropertyReportRepository propertyReportRepository,
            UserRepository userRepository,
            PropertyImageRepository propertyImageRepository
    ) {
        this.propertyRepository = propertyRepository;
        this.amenityRepository = amenityRepository;
        this.approvalHistoryRepository = approvalHistoryRepository;
        this.locationHistoryRepository = locationHistoryRepository;
        this.verificationAuditHistoryRepository = verificationAuditHistoryRepository;
        this.propertyReportRepository = propertyReportRepository;
        this.userRepository = userRepository;
        this.propertyImageRepository = propertyImageRepository;
    }

    @Transactional
    public PropertyDtos.PropertySummaryDto submitProperty(Long submitterId, PropertyDtos.CreatePropertyRequest req) {
        User submitter = userRepository.findById(submitterId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("User account not found."));
        if (!"ACTIVE".equalsIgnoreCase(submitter.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Suspended accounts cannot submit listings.");
        }
        requireVerifiedEmail(submitter);
        boolean canSubmit = UserRole.parse(submitter.getRole())
                .map(UserRole::canSubmitProperties)
                .orElse(false);
        if (!canSubmit) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Only Owner, Seller, or Broker accounts can submit properties."
            );
        }
        validateCoordinates(req.latitude(), req.longitude());

        // Offline synchronization idempotency: prevent duplicate submissions on retry
        String cleanSubmissionId = req.clientSubmissionId() != null && !req.clientSubmissionId().isBlank()
                ? req.clientSubmissionId().trim()
                : null;
        if (cleanSubmissionId != null) {
            Optional<Property> existing = propertyRepository.findByOwnerIdAndClientSubmissionId(
                    submitter.getId(), cleanSubmissionId
            );
            if (existing.isPresent()) {
                return AdminPropertyApprovalService.toPropertySummary(existing.get());
            }
        }

        Property property = new Property();
        property.setOwnerId(submitter.getId());
        property.setClientSubmissionId(cleanSubmissionId);
        applyPropertyFields(property, req);

        // Server unconditionally controls initial status, verification flags, and submission metadata
        property.setStatus("PENDING_APPROVAL");
        property.setLocationVerified(false);
        property.setLegacyPreV5Verified(false);
        property.setVerifiedBadge(false);
        property.setRejectionReason(null);
        property.setSubmissionCount(1);

        Property saved = propertyRepository.saveAndFlush(property);
        replaceAmenities(saved.getId(), req.amenities());

        PropertyLocationHistory initialLoc = new PropertyLocationHistory();
        initialLoc.setPropertyId(saved.getId());
        initialLoc.setChangedByUserId(submitter.getId());
        initialLoc.setPreviousLat(null);
        initialLoc.setPreviousLng(null);
        initialLoc.setNewLat(saved.getLatitude());
        initialLoc.setNewLng(saved.getLongitude());
        initialLoc.setGeofenceRadiusMeters(saved.getGeofenceRadiusMeters());
        initialLoc.setNote("Initial property coordinates registered upon listing submission.");
        locationHistoryRepository.save(initialLoc);

        PropertyApprovalHistory history = new PropertyApprovalHistory();
        history.setPropertyId(saved.getId());
        history.setAdminId(null);
        history.setAdminEmail(submitter.getEmail());
        history.setActionType("SUBMITTED");
        history.setPreviousStatus("NEW");
        history.setNewStatus("PENDING_APPROVAL");
        history.setDecisionNote("Property submitted by " + submitter.getFullName() + " for mandatory administrator approval.");
        approvalHistoryRepository.save(history);

        return AdminPropertyApprovalService.toPropertySummary(saved);
    }

    @Transactional
    public PropertyDtos.PropertySummaryDto updateProperty(
            Long submitterId,
            Long propertyId,
            PropertyDtos.CreatePropertyRequest req
    ) {
        User submitter = userRepository.findById(submitterId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("User account not found."));
        if (!"ACTIVE".equalsIgnoreCase(submitter.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Suspended accounts cannot edit listings.");
        }
        requireVerifiedEmail(submitter);
        validateCoordinates(req.latitude(), req.longitude());

        Property property = propertyRepository.findById(propertyId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property not found."));

        if (!property.getOwnerId().equals(submitter.getId())) {
            throw new ApiExceptions.ForbiddenOperationException("You can only edit your own property listings.");
        }
        if ("DELETED".equalsIgnoreCase(property.getStatus())) {
            throw new ApiExceptions.ConflictException("Deleted properties cannot be edited.");
        }

        String previousStatus = property.getStatus();
        double previousLat = property.getLatitude();
        double previousLng = property.getLongitude();
        boolean wasVerified = property.isLocationVerified() || property.isLegacyPreV5Verified();
        boolean coordinatesChanged = Math.abs(previousLat - req.latitude()) > COORDINATE_CHANGE_EPSILON
                || Math.abs(previousLng - req.longitude()) > COORDINATE_CHANGE_EPSILON;
        boolean criticalChange = isCriticalModification(property, req) || coordinatesChanged;

        // Preserve original submittedAt (updatable = false on entity)
        applyPropertyFields(property, req);

        if (coordinatesChanged) {
            property.setLocationVerified(false);
            property.setLegacyPreV5Verified(false);
            property.setVerifiedBadge(false);
        }

        boolean requiresReapproval = "CHANGES_REQUESTED".equals(previousStatus)
                || "REJECTED".equals(previousStatus)
                || ("APPROVED".equals(previousStatus) && criticalChange)
                || (coordinatesChanged && wasVerified);

        if (requiresReapproval) {
            property.setStatus("PENDING_APPROVAL");
            property.setVerifiedBadge(false);
            property.setRejectionReason(null);
            property.setResubmittedAt(Instant.now());
            property.setSubmissionCount(property.getSubmissionCount() + 1);
        }

        Property saved = propertyRepository.saveAndFlush(property);
        replaceAmenities(saved.getId(), req.amenities());

        if (coordinatesChanged) {
            PropertyLocationHistory locHistory = new PropertyLocationHistory();
            locHistory.setPropertyId(saved.getId());
            locHistory.setChangedByUserId(submitter.getId());
            locHistory.setPreviousLat(previousLat);
            locHistory.setPreviousLng(previousLng);
            locHistory.setNewLat(saved.getLatitude());
            locHistory.setNewLng(saved.getLongitude());
            locHistory.setGeofenceRadiusMeters(saved.getGeofenceRadiusMeters());
            locHistory.setNote(wasVerified
                    ? "Coordinates modified after prior verification; location_verified reset to FALSE and fresh live photo verification is required."
                    : "Property coordinates updated by owner.");
            locationHistoryRepository.save(locHistory);

            VerificationAuditHistory audit = new VerificationAuditHistory();
            audit.setSubmissionId(null);
            audit.setPropertyId(saved.getId());
            audit.setActorUserId(submitter.getId());
            audit.setActorRole(submitter.getRole());
            audit.setAction("COORDINATES_CHANGED_VERIFICATION_RESET");
            audit.setDetails(String.format(Locale.US,
                    "Coordinates changed from (%.6f, %.6f) to (%.6f, %.6f); location_verified reset to FALSE.",
                    previousLat, previousLng, saved.getLatitude(), saved.getLongitude()));
            verificationAuditHistoryRepository.save(audit);
        }

        if (requiresReapproval) {
            PropertyApprovalHistory history = new PropertyApprovalHistory();
            history.setPropertyId(saved.getId());
            history.setAdminId(null);
            history.setAdminEmail(submitter.getEmail());
            history.setActionType("RESUBMITTED");
            history.setPreviousStatus(previousStatus);
            history.setNewStatus("PENDING_APPROVAL");
            history.setDecisionNote(coordinatesChanged
                    ? "Property coordinates changed; location verification reset and listing returned to PENDING_APPROVAL."
                    : criticalChange
                    ? "Listing updated with critical detail changes; returned to PENDING_APPROVAL for administrator re-review."
                    : "Listing updated and resubmitted for administrator review.");
            approvalHistoryRepository.save(history);
        }

        return AdminPropertyApprovalService.toPropertySummary(saved);
    }

    @Transactional
    public PropertyDtos.PropertySummaryDto softDeleteOwnProperty(Long submitterId, Long propertyId) {
        User submitter = userRepository.findById(submitterId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("User account not found."));
        if (!"ACTIVE".equalsIgnoreCase(submitter.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Suspended accounts cannot archive listings.");
        }
        requireVerifiedEmail(submitter);
        Property property = propertyRepository.findById(propertyId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property not found."));

        if (!property.getOwnerId().equals(submitter.getId())) {
            throw new ApiExceptions.ForbiddenOperationException("You can only archive your own property listings.");
        }
        if ("DELETED".equalsIgnoreCase(property.getStatus())) {
            return AdminPropertyApprovalService.toPropertySummary(property);
        }

        String previousStatus = property.getStatus();
        property.setStatus("DELETED");
        property.setVerifiedBadge(false);
        property.setDeletedAt(Instant.now());
        property.setDeletionReason("Archived by property owner");
        Property saved = propertyRepository.saveAndFlush(property);

        PropertyApprovalHistory history = new PropertyApprovalHistory();
        history.setPropertyId(saved.getId());
        history.setAdminId(null);
        history.setAdminEmail(submitter.getEmail());
        history.setActionType("SOFT_DELETED");
        history.setPreviousStatus(previousStatus);
        history.setNewStatus("DELETED");
        history.setDecisionNote("Property archived by owner; immutable verification & approval history retained.");
        approvalHistoryRepository.save(history);

        return AdminPropertyApprovalService.toPropertySummary(saved);
    }

    @Transactional
    public void reportProperty(Long reporterId, Long propertyId, String reasonCategory, String details) {
        User reporter = userRepository.findById(reporterId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("User account not found."));
        if (!"ACTIVE".equalsIgnoreCase(reporter.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Suspended accounts cannot submit property reports.");
        }
        requireVerifiedEmail(reporter);
        Property property = propertyRepository.findById(propertyId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property not found."));
        if ("DELETED".equalsIgnoreCase(property.getStatus())) {
            throw new ApiExceptions.ConflictException("Cannot report a deleted listing.");
        }
        if (reasonCategory == null || reasonCategory.isBlank() || details == null || details.trim().length() < 5) {
            throw new ApiExceptions.BadRequestException("Report category and details (min 5 characters) are required.");
        }

        PropertyReport report = new PropertyReport();
        report.setPropertyId(property.getId());
        report.setReporterId(reporter.getId());
        report.setReasonCategory(reasonCategory.trim().toUpperCase(Locale.ROOT));
        report.setDetails(details.trim());
        report.setStatus("OPEN");
        propertyReportRepository.save(report);
    }

    @Transactional(readOnly = true)
    public PropertyDtos.PropertySummaryDto getPropertyById(Long propertyId, Long requesterUserId) {
        Property property = propertyRepository.findById(propertyId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property not found."));
        boolean isOwner = requesterUserId != null && property.getOwnerId().equals(requesterUserId);
        if (isOwner) {
            return AdminPropertyApprovalService.toPropertySummary(property, loadImageUrlsForProperty(property.getId()));
        }
        if (!"APPROVED".equalsIgnoreCase(property.getStatus())) {
            throw new ApiExceptions.ResourceNotFoundException("Property not found.");
        }
        return AdminPropertyApprovalService.toPropertySummary(property, loadImageUrlsForProperty(property.getId()));
    }

    @Transactional(readOnly = true)
    public List<PropertyDtos.PropertySummaryDto> getOwnerProperties(Long ownerId) {
        List<Property> props = propertyRepository.findByOwnerIdAndStatusNotOrderBySubmittedAtDesc(ownerId, "DELETED");
        Map<Long, List<String>> imageMap = loadImageUrlsByPropertyIds(props);
        return props.stream()
                .map(p -> AdminPropertyApprovalService.toPropertySummary(p, imageMap.getOrDefault(p.getId(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public PropertyDtos.PagedResponse<PropertyDtos.PropertySummaryDto> searchApprovedProperties(
            String purpose,
            String city,
            String locality,
            Integer bhk,
            Long minPrice,
            Long maxPrice,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(50, Math.max(1, size));

        Specification<Property> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            // MANDATORY C2 INVARIANT: public search NEVER returns unapproved listings
            predicates.add(cb.equal(root.get("status"), "APPROVED"));

            if (purpose != null && !purpose.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("purpose")), purpose.trim().toUpperCase(Locale.ROOT)));
            }
            if (city != null && !city.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("city")), "%" + city.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (locality != null && !locality.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("locality")), "%" + locality.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (bhk != null && bhk > 0) {
                predicates.add(cb.equal(root.get("bhk"), bhk.shortValue()));
            }
            if (minPrice != null && minPrice > 0) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("priceAmount"), minPrice));
            }
            if (maxPrice != null && maxPrice > 0) {
                predicates.add(cb.lessThanOrEqualTo(root.get("priceAmount"), maxPrice));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Property> result = propertyRepository.findAll(
                spec,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "approvedAt"))
        );

        Map<Long, List<String>> imageMap = loadImageUrlsByPropertyIds(result.getContent());
        return new PropertyDtos.PagedResponse<>(
                result.getContent().stream()
                        .map(p -> AdminPropertyApprovalService.toPropertySummary(p, imageMap.getOrDefault(p.getId(), List.of())))
                        .toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    private List<String> loadImageUrlsForProperty(Long propertyId) {
        if (propertyImageRepository == null || propertyId == null) {
            return List.of();
        }
        return propertyImageRepository.findByPropertyIdOrderBySortOrderAscIdAsc(propertyId).stream()
                .map(PropertyImageService::toPublicOrAuthUrl)
                .filter(url -> !url.isBlank())
                .toList();
    }

    private Map<Long, List<String>> loadImageUrlsByPropertyIds(List<Property> properties) {
        Map<Long, List<String>> map = new HashMap<>();
        if (propertyImageRepository == null || properties == null || properties.isEmpty()) {
            return map;
        }
        List<Long> ids = properties.stream().map(Property::getId).toList();
        List<PropertyImage> allImages = propertyImageRepository.findByPropertyIdIn(ids);
        Map<Long, List<PropertyImage>> grouped = new HashMap<>();
        for (PropertyImage img : allImages) {
            grouped.computeIfAbsent(img.getPropertyId(), k -> new ArrayList<>()).add(img);
        }
        for (Map.Entry<Long, List<PropertyImage>> entry : grouped.entrySet()) {
            entry.getValue().sort(Comparator
                    .comparing(PropertyImage::isCover).reversed()
                    .thenComparingInt(PropertyImage::getSortOrder)
                    .thenComparing(PropertyImage::getId));
            map.put(entry.getKey(), entry.getValue().stream()
                    .map(PropertyImageService::toPublicOrAuthUrl)
                    .filter(url -> !url.isBlank())
                    .toList());
        }
        return map;
    }

    private void applyPropertyFields(Property property, PropertyDtos.CreatePropertyRequest req) {
        property.setTitle(req.title().trim());
        property.setDescription(req.description().trim());
        property.setPurpose(req.purpose().trim().toUpperCase(Locale.ROOT));
        property.setPropertyType(req.propertyType().trim().toUpperCase(Locale.ROOT));
        property.setPriceAmount(req.priceAmount());
        property.setDepositAmount(req.depositAmount() != null ? req.depositAmount() : 0L);
        property.setBhk(req.bhk());
        property.setBathrooms(req.bathrooms());
        property.setAreaSqft(req.areaSqft());
        property.setFurnishing(req.furnishing().trim().toUpperCase(Locale.ROOT));
        if (req.tenantPreference() != null && !req.tenantPreference().isBlank()) {
            property.setTenantPreference(req.tenantPreference().trim().toUpperCase(Locale.ROOT));
        }
        if (req.availabilityDate() != null && !req.availabilityDate().isBlank()) {
            property.setAvailabilityDate(req.availabilityDate().trim());
        }
        if (req.ownershipInfo() != null && !req.ownershipInfo().isBlank()) {
            property.setOwnershipInfo(req.ownershipInfo().trim());
        }
        property.setCity(req.city().trim());
        property.setState(req.state() != null ? req.state().trim() : "");
        property.setLocality(req.locality().trim());
        property.setAddress(req.address().trim());
        property.setLatitude(req.latitude());
        property.setLongitude(req.longitude());
    }

    private boolean isCriticalModification(Property existing, PropertyDtos.CreatePropertyRequest incoming) {
        boolean priceChanged = !existing.getPriceAmount().equals(incoming.priceAmount());
        boolean addressChanged = !existing.getAddress().equalsIgnoreCase(incoming.address().trim())
                || !existing.getCity().equalsIgnoreCase(incoming.city().trim())
                || Math.abs(existing.getLatitude() - incoming.latitude()) > 0.0005
                || Math.abs(existing.getLongitude() - incoming.longitude()) > 0.0005;
        boolean structureChanged = existing.getBhk() != incoming.bhk()
                || existing.getAreaSqft() != incoming.areaSqft()
                || !existing.getPropertyType().equalsIgnoreCase(incoming.propertyType().trim());
        boolean ownershipChanged = incoming.ownershipInfo() != null
                && !incoming.ownershipInfo().isBlank()
                && !existing.getOwnershipInfo().equalsIgnoreCase(incoming.ownershipInfo().trim());
        return priceChanged || addressChanged || structureChanged || ownershipChanged;
    }

    private void replaceAmenities(Long propertyId, List<String> amenities) {
        if (amenities == null) {
            return;
        }
        amenityRepository.deleteByPropertyId(propertyId);
        for (String a : amenities) {
            if (a != null && !a.isBlank()) {
                PropertyAmenity item = new PropertyAmenity();
                item.setPropertyId(propertyId);
                item.setAmenity(a.trim());
                amenityRepository.save(item);
            }
        }
    }

    private void requireVerifiedEmail(User user) {
        if (!user.isEmailVerified()) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Please verify your email address via OTP before performing this action."
            );
        }
    }

    private void validateCoordinates(Double latitude, Double longitude) {
        if (latitude == null || !Double.isFinite(latitude) || latitude < -90.0 || latitude > 90.0) {
            throw new ApiExceptions.BadRequestException("Latitude must be a finite number between -90 and 90.");
        }
        if (longitude == null || !Double.isFinite(longitude) || longitude < -180.0 || longitude > 180.0) {
            throw new ApiExceptions.BadRequestException("Longitude must be a finite number between -180 and 180.");
        }
    }
}
