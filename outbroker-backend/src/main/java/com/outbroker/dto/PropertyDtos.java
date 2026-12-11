package com.outbroker.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class PropertyDtos {
    private PropertyDtos() {}

    public record CreatePropertyRequest(
            @NotBlank @Size(min = 5, max = 200) String title,
            @NotBlank @Size(min = 10, max = 5000) String description,
            @NotBlank String purpose,
            @NotBlank String propertyType,
            @NotNull @Min(1) Long priceAmount,
            @Min(0) Long depositAmount,
            @Min(0) short bhk,
            @Min(0) short bathrooms,
            @Min(1) int areaSqft,
            @NotBlank String furnishing,
            String tenantPreference,
            String availabilityDate,
            String ownershipInfo,
            @NotBlank String city,
            String state,
            @NotBlank String locality,
            @NotBlank String address,
            @NotNull
            @DecimalMin(value = "-90.0", message = "Latitude must be between -90 and 90")
            @DecimalMax(value = "90.0", message = "Latitude must be between -90 and 90")
            Double latitude,
            @NotNull
            @DecimalMin(value = "-180.0", message = "Longitude must be between -180 and 180")
            @DecimalMax(value = "180.0", message = "Longitude must be between -180 and 180")
            Double longitude,
            List<String> amenities,
            @Size(max = 128) String clientSubmissionId
    ) {
        public CreatePropertyRequest(
                String title, String description, String purpose, String propertyType,
                Long priceAmount, Long depositAmount, short bhk, short bathrooms,
                int areaSqft, String furnishing, String tenantPreference, String availabilityDate,
                String ownershipInfo, String city, String state, String locality,
                String address, Double latitude, Double longitude, List<String> amenities
        ) {
            this(title, description, purpose, propertyType, priceAmount, depositAmount, bhk, bathrooms,
                    areaSqft, furnishing, tenantPreference, availabilityDate, ownershipInfo, city, state,
                    locality, address, latitude, longitude, amenities, null);
        }
    }

    public record PropertySummaryDto(
            Long id,
            Long ownerId,
            String title,
            String description,
            String purpose,
            String propertyType,
            Long priceAmount,
            Long depositAmount,
            short bhk,
            short bathrooms,
            int areaSqft,
            String furnishing,
            String city,
            String state,
            String locality,
            String address,
            double latitude,
            double longitude,
            String status,
            boolean verifiedBadge,
            boolean locationVerified,
            String rejectionReason,
            Instant submittedAt,
            Instant updatedAt,
            Instant approvedAt,
            int submissionCount,
            Long version,
            String clientSubmissionId,
            Instant deletedAt,
            String deletionReason,
            List<String> imageUrls
    ) {
        public PropertySummaryDto(
                Long id,
                Long ownerId,
                String title,
                String description,
                String purpose,
                String propertyType,
                Long priceAmount,
                Long depositAmount,
                short bhk,
                short bathrooms,
                int areaSqft,
                String furnishing,
                String city,
                String state,
                String locality,
                String address,
                double latitude,
                double longitude,
                String status,
                boolean verifiedBadge,
                boolean locationVerified,
                String rejectionReason,
                Instant submittedAt,
                Instant updatedAt,
                Instant approvedAt,
                int submissionCount,
                Long version,
                String clientSubmissionId,
                Instant deletedAt,
                String deletionReason
        ) {
            this(id, ownerId, title, description, purpose, propertyType, priceAmount, depositAmount,
                    bhk, bathrooms, areaSqft, furnishing, city, state, locality, address, latitude,
                    longitude, status, verifiedBadge, locationVerified, rejectionReason, submittedAt,
                    updatedAt, approvedAt, submissionCount, version, clientSubmissionId, deletedAt,
                    deletionReason, List.of());
        }
    }

    public record ApprovalQueueItemDto(
            Long propertyId,
            String title,
            String submittedByName,
            Long submitterId,
            String submitterRole,
            String propertyType,
            String purpose,
            Long priceAmount,
            String locality,
            String city,
            String state,
            Instant submittedAt,
            Instant updatedAt,
            Instant resubmittedAt,
            int submissionCount,
            int documentCount,
            int verifiedDocumentCount,
            int pendingDocumentCount,
            int rejectedDocumentCount,
            String documentSummaryStatus,
            int imageCount,
            String status,
            Long assignedAdminId,
            String assignedAdminName,
            Long version
    ) {}

    public record AdminDashboardSummaryResponse(
            long totalProperties,
            long pendingApproval,
            long underReview,
            long approvedProperties,
            long rejectedProperties,
            long changesRequested,
            long documentsPendingVerification,
            long totalUsers,
            List<ApprovalQueueItemDto> recentPending
    ) {}

    public record PagedResponse<T>(
            List<T> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {}

    public record SubmitterInfoDto(
            Long id,
            String fullName,
            String email,
            String phone,
            String role,
            String status,
            String city,
            boolean emailVerified,
            boolean phoneVerified
    ) {}

    public record PropertyImageDto(
            Long id,
            String imageUrl,
            boolean cover,
            int sortOrder,
            String verificationStatus,
            Instant createdAt
    ) {}

    public record PropertyDocumentDto(
            Long id,
            Long propertyId,
            String documentType,
            String fileName,
            String mimeType,
            long fileSizeBytes,
            Long uploaderId,
            String uploadedByName,
            Instant uploadedAt,
            String verificationStatus,
            Long verifiedByAdminId,
            String verifiedByName,
            Instant verifiedAt,
            String rejectionReason,
            String adminNote
    ) {}

    public record ApprovalHistoryEntryDto(
            Long id,
            Long propertyId,
            Long adminId,
            String adminEmail,
            String actionType,
            String previousStatus,
            String newStatus,
            String decisionNote,
            Instant createdAt
    ) {}

    public record DocumentVerificationHistoryDto(
            Long id,
            Long documentId,
            Long adminId,
            String adminEmail,
            String previousStatus,
            String newStatus,
            String reason,
            String remarks,
            Instant createdAt
    ) {}

    public record GpsLogEntryDto(
            Long id,
            Long propertyId,
            Long userId,
            Double capturedLat,
            Double capturedLng,
            Double distanceMeters,
            double geofenceRadiusMeters,
            Float accuracyMeters,
            boolean mockDetected,
            String result,
            String reason,
            Instant createdAt
    ) {}

    public record PropertyReviewDetailDto(
            PropertySummaryDto property,
            List<String> amenities,
            List<PropertyImageDto> images,
            SubmitterInfoDto submitter,
            Long assignedAdminId,
            String assignedAdminName,
            Instant reviewStartedAt,
            Instant reviewedAt,
            Instant rejectedAt,
            Instant changesRequestedAt,
            Instant resubmittedAt,
            List<PropertyDocumentDto> documents,
            List<ApprovalHistoryEntryDto> approvalHistory,
            List<DocumentVerificationHistoryDto> documentHistory,
            List<GpsLogEntryDto> gpsLogs
    ) {}

    public record CreatePropertyReportRequest(
            String reasonCategory,
            String details
    ) {}

    public record AdminDecisionRequest(
            String note,
            Long expectedVersion
    ) {}

    public record AssignAdminRequest(
            Long adminId,
            Long expectedVersion
    ) {}

    public record DocumentDecisionRequest(
            String reason,
            String remarks
    ) {}

    public record SignedDocumentAccessDto(
            Long documentId,
            String fileName,
            String mimeType,
            String accessUrl,
            Instant expiresAt
    ) {}
}
