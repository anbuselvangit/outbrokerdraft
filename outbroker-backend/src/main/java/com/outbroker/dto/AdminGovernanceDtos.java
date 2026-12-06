package com.outbroker.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class AdminGovernanceDtos {
    private AdminGovernanceDtos() {}

    public record AdminUserRowDto(
            Long id,
            String fullName,
            String email,
            String phone,
            String role,
            String status,
            String city,
            boolean emailVerified,
            boolean phoneVerified,
            boolean mustChangePassword,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record UpdateUserStatusRequest(
            String status, // ACTIVE or SUSPENDED
            String reason
    ) {}

    public record PropertyReportRowDto(
            Long id,
            Long propertyId,
            String propertyTitle,
            String propertyStatus,
            Long reporterId,
            String reporterName,
            String reporterEmail,
            String reasonCategory,
            String details,
            String status,
            Long resolvedByAdminId,
            String resolutionNote,
            Instant createdAt
    ) {}

    public record ResolveReportRequest(
            String status, // RESOLVED or DISMISSED
            String resolutionNote,
            boolean suspendListing
    ) {}

    public record AdminAnalyticsResponse(
            long totalActiveListings,
            long pendingApproval,
            long underReview,
            long approvedListings,
            long rejectedListings,
            long changesRequestedListings,
            long suspendedListings,
            long deletedListings,
            double approvalRatePercent,
            long openReports,
            long resolvedReports,
            long totalUsers,
            long activeUsers,
            long suspendedUsers,
            Map<String, Long> usersByRole,
            Map<String, Long> listingsByCity,
            Map<String, Long> listingsByPurpose,
            Map<String, Long> listingsByType,
            Map<String, Long> gpsVerificationsByResult
    ) {}

    public record AdminActivityLogRowDto(
            Long id,
            Long adminId,
            String adminEmail,
            String actionType,
            String targetType,
            Long targetId,
            String summary,
            Instant createdAt
    ) {}

    public record SystemSettingDto(
            String settingKey,
            String settingValue,
            String description,
            String valueType,
            Instant updatedAt
    ) {}

    public record UpdateSystemSettingRequest(
            String settingValue
    ) {}
}
