package com.outbroker.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class ModeratorPermissionDtos {
    private ModeratorPermissionDtos() {}

    public record PermissionModuleDto(
            String moduleKey,
            String displayName,
            String description,
            boolean supportsRead,
            boolean supportsWrite,
            boolean supportsCreate,
            boolean supportsEdit,
            boolean supportsModify,
            boolean supportsDelete,
            boolean allowModeratorGrant
    ) {}

    public record EffectiveModulePermissionDto(
            Long id,
            String moduleKey,
            String displayName,
            boolean canRead,
            boolean canWrite,
            boolean canCreate,
            boolean canEdit,
            boolean canModify,
            boolean canDelete,
            boolean active,
            Long grantedByAdminId,
            String grantedByEmail,
            Instant grantedAt,
            Instant expiresAt,
            long permissionVersion,
            Instant updatedAt
    ) {}

    public record ModeratorSummaryDto(
            Long id,
            String fullName,
            String email,
            String phone,
            String role,
            String status,
            String city,
            boolean mustChangePassword,
            long permissionVersion,
            Instant createdAt,
            Instant updatedAt,
            List<EffectiveModulePermissionDto> permissions
    ) {}

    public record ModeratorDetailDto(
            ModeratorSummaryDto moderator,
            List<PermissionRequestDto> requests,
            List<PermissionAuditEntryDto> auditHistory
    ) {}

    public record CreateModeratorRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 120)
            String fullName,

            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email,

            @NotBlank(message = "Phone is required")
            @Pattern(regexp = "^[+]?[0-9\\s-]{10,20}$", message = "Enter a valid phone number")
            String phone,

            @NotBlank(message = "Temporary password is required")
            @Size(min = 12, max = 100, message = "Moderator password must be at least 12 characters")
            String password,

            String city,
            List<String> initialReadOnlyModules,
            String reason
    ) {}

    public record UpdateModeratorStatusRequest(
            @NotBlank String status, // ACTIVE or SUSPENDED
            @NotBlank @Size(min = 5, max = 500) String reason
    ) {}

    public record AssignModuleReadOnlyRequest(
            @NotBlank String moduleKey,
            @NotBlank @Size(min = 5, max = 500) String reason,
            Integer durationHours
    ) {}

    public record UpdateModulePermissionsRequest(
            boolean canRead,
            boolean canWrite,
            boolean canCreate,
            boolean canEdit,
            boolean canModify,
            boolean canDelete,
            Integer durationHours, // null = permanent if permanent=true or keep existing
            Boolean permanent,
            @NotBlank @Size(min = 5, max = 500) String reason
    ) {}

    public record RevokePermissionRequest(
            @NotBlank String moduleKey,
            String operation, // null or "ALL" revokes entire module; otherwise exact operation
            @NotBlank @Size(min = 5, max = 500) String reason
    ) {}

    public record RevokeAllPermissionsRequest(
            @NotBlank @Size(min = 5, max = 500) String reason
    ) {}

    public record SubmitPermissionRequestDto(
            @NotBlank String moduleKey,
            @NotBlank String requestedOperation, // READ, WRITE, CREATE, EDIT, MODIFY, DELETE
            @NotBlank @Size(min = 5, max = 500) String reason,
            Integer requestedDurationHours
    ) {}

    public record ApprovePermissionRequestDto(
            String approvedOperation, // optional override to grant an alternate/lower operation
            Integer durationHours,    // null + permanent=true => permanent grant
            Boolean permanent,
            @NotBlank @Size(min = 5, max = 500) String decisionReason
    ) {}

    public record RejectPermissionRequestDto(
            @NotBlank @Size(min = 5, max = 500) String decisionReason
    ) {}

    public record PermissionRequestDto(
            Long id,
            Long moderatorUserId,
            String moderatorName,
            String moderatorEmail,
            String moduleKey,
            String moduleDisplayName,
            String requestedOperation,
            String reason,
            Integer requestedDurationHours,
            String status,
            Long reviewedByAdminId,
            String reviewedByEmail,
            Instant reviewedAt,
            String decisionReason,
            String grantedOperation,
            Instant grantedExpiresAt,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record PermissionAuditEntryDto(
            Long id,
            Long actorUserId,
            String actorRole,
            String actorEmail,
            Long moderatorUserId,
            String moderatorEmail,
            String moduleKey,
            String actionType,
            Long relatedRequestId,
            Long relatedPermissionId,
            String previousValuesJson,
            String newValuesJson,
            String reason,
            Instant createdAt
    ) {}
}
