package com.outbroker.dto;

import java.time.Instant;
import java.util.List;

public final class VerificationDtos {

    private VerificationDtos() {}

    public record ChallengeResponse(
            String nonce,
            Instant expiresAt,
            double geofenceRadiusMeters,
            double maxAccuracyMeters,
            long maxPhotoBytes,
            String notice
    ) {}

    public record VerificationUploadResult(
            boolean passed,
            Long submissionId,
            String status,
            String resultCode,
            Double distanceMeters,
            Float accuracyMeters,
            double geofenceRadiusMeters,
            double maxAccuracyMeters,
            String message
    ) {}

    /**
     * Owner-scoped status view. Exposes only the owner's own verification state and rejection reason;
     * never exposes private storage keys or any other user's coordinates or photos.
     */
    public record OwnerVerificationStatusDto(
            Long propertyId,
            boolean locationVerified,
            boolean legacyPreV5Verified,
            Long latestSubmissionId,
            String status,
            Double distanceMeters,
            Float accuracyMeters,
            double geofenceRadiusMeters,
            double maxAccuracyMeters,
            Instant capturedAt,
            Instant receivedAt,
            Instant reviewedAt,
            String rejectionReason
    ) {}

    public record VerificationAuditEntryDto(
            Long id,
            Long submissionId,
            Long propertyId,
            Long actorUserId,
            String actorRole,
            String action,
            String details,
            Instant createdAt
    ) {}

    public record AdminVerificationSubmissionDto(
            Long id,
            Long propertyId,
            String propertyTitle,
            String propertyAddress,
            String city,
            String locality,
            double registeredLat,
            double registeredLng,
            double geofenceRadiusMeters,
            double maxAccuracyMeters,
            Long userId,
            String submitterName,
            String submitterEmail,
            double capturedLat,
            double capturedLng,
            float accuracyMeters,
            double distanceMeters,
            String sha256,
            String nonce,
            Instant capturedAt,
            Instant receivedAt,
            String status,
            Long reviewedBy,
            String reviewedByEmail,
            Instant reviewedAt,
            String rejectionReason,
            String photoStreamPath,
            List<VerificationAuditEntryDto> auditHistory
    ) {}

    public record VerificationDecisionRequest(
            String note
    ) {}

    public record CustomerNotificationDto(
            Long id,
            String title,
            String body,
            String type,
            Long relatedPropertyId,
            boolean read,
            Instant createdAt
    ) {}
}
