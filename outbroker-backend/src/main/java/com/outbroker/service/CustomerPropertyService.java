package com.outbroker.service;

import com.outbroker.common.ApiExceptions;
import com.outbroker.dto.PropertyDtos;
import com.outbroker.entity.Property;
import com.outbroker.entity.PropertyAmenity;
import com.outbroker.entity.PropertyApprovalHistory;
import com.outbroker.entity.PropertyReport;
import com.outbroker.entity.User;
import com.outbroker.entity.UserRole;
import com.outbroker.repository.PropertyAmenityRepository;
import com.outbroker.repository.PropertyApprovalHistoryRepository;
import com.outbroker.repository.PropertyReportRepository;
import com.outbroker.repository.PropertyRepository;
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
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Authoritative Customer Property Service (C2).
 * - Always assigns PENDING_APPROVAL and server-side UTC submitted_at on submission.
 * - Deduplicates offline retry submissions via (owner_id, client_submission_id).
 * - Preserves original submitted_at across edits; triggers re-approval on critical updates.
 * - Soft-deletes listings so audit/approval/document history is never destroyed.
 * - Restricts public customer search strictly to server-APPROVED listings.
 */
@Service
public class CustomerPropertyService {

    private final PropertyRepository propertyRepository;
    private final PropertyAmenityRepository amenityRepository;
    private final PropertyApprovalHistoryRepository approvalHistoryRepository;
    private final PropertyReportRepository propertyReportRepository;
    private final UserRepository userRepository;

    public CustomerPropertyService(
            PropertyRepository propertyRepository,
            PropertyAmenityRepository amenityRepository,
            PropertyApprovalHistoryRepository approvalHistoryRepository,
            PropertyReportRepository propertyReportRepository,
            UserRepository userRepository
    ) {
        this.propertyRepository = propertyRepository;
        this.amenityRepository = amenityRepository;
        this.approvalHistoryRepository = approvalHistoryRepository;
        this.propertyReportRepository = propertyReportRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public PropertyDtos.PropertySummaryDto submitProperty(Long submitterId, PropertyDtos.CreatePropertyRequest req) {
        User submitter = userRepository.findById(submitterId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("User account not found."));
        if (!"ACTIVE".equalsIgnoreCase(submitter.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Suspended accounts cannot submit listings.");
        }
        boolean canSubmit = UserRole.parse(submitter.getRole())
                .map(UserRole::canSubmitProperties)
                .orElse(false);
        if (!canSubmit) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Only Owner, Seller, or Broker accounts can submit properties."
            );
        }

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

        // Server unconditionally controls initial status and submission metadata
        property.setStatus("PENDING_APPROVAL");
        property.setVerifiedBadge(false);
        property.setRejectionReason(null);
        property.setSubmissionCount(1);

        Property saved = propertyRepository.saveAndFlush(property);
        replaceAmenities(saved.getId(), req.amenities());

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
        Property property = propertyRepository.findById(propertyId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property not found."));

        if (!property.getOwnerId().equals(submitter.getId())) {
            throw new ApiExceptions.ForbiddenOperationException("You can only edit your own property listings.");
        }
        if ("DELETED".equalsIgnoreCase(property.getStatus())) {
            throw new ApiExceptions.ConflictException("Deleted properties cannot be edited.");
        }

        String previousStatus = property.getStatus();
        boolean criticalChange = isCriticalModification(property, req);

        // Preserve original submittedAt (updatable = false on entity)
        applyPropertyFields(property, req);

        boolean requiresReapproval = "CHANGES_REQUESTED".equals(previousStatus)
                || "REJECTED".equals(previousStatus)
                || ("APPROVED".equals(previousStatus) && criticalChange);

        if (requiresReapproval) {
            property.setStatus("PENDING_APPROVAL");
            property.setVerifiedBadge(false);
            property.setRejectionReason(null);
            property.setResubmittedAt(Instant.now());
            property.setSubmissionCount(property.getSubmissionCount() + 1);
        }

        Property saved = propertyRepository.saveAndFlush(property);
        replaceAmenities(saved.getId(), req.amenities());

        if (requiresReapproval) {
            PropertyApprovalHistory history = new PropertyApprovalHistory();
            history.setPropertyId(saved.getId());
            history.setAdminId(null);
            history.setAdminEmail(submitter.getEmail());
            history.setActionType("RESUBMITTED");
            history.setPreviousStatus(previousStatus);
            history.setNewStatus("PENDING_APPROVAL");
            history.setDecisionNote(criticalChange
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
    public List<PropertyDtos.PropertySummaryDto> getOwnerProperties(Long ownerId) {
        return propertyRepository.findByOwnerIdAndStatusNotOrderBySubmittedAtDesc(ownerId, "DELETED").stream()
                .map(AdminPropertyApprovalService::toPropertySummary)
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

        return new PropertyDtos.PagedResponse<>(
                result.getContent().stream().map(AdminPropertyApprovalService::toPropertySummary).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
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
}
