package com.outbroker.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AdminAuthDtos {
    private AdminAuthDtos() {}

    public record SetupStatusResponse(
            boolean setupRequired,
            boolean envManaged,
            String message
    ) {}

    public record InitialAdminSetupRequest(
            @NotBlank(message = "Administrator name is required")
            @Size(min = 2, max = 120)
            String fullName,

            @NotBlank(message = "Administrator email is required")
            @Email(message = "Enter a valid email address")
            String email,

            @NotBlank(message = "Contact phone is required")
            @Pattern(regexp = "^[+]?[0-9\\s-]{10,20}$", message = "Enter a valid phone number")
            String phone,

            @NotBlank(message = "Password is required")
            @Size(min = 12, max = 100, message = "Admin password must be at least 12 characters")
            String password
    ) {}

    public record ChangePasswordRequest(
            @NotBlank(message = "Current password is required")
            String currentPassword,

            @NotBlank(message = "New password is required")
            @Size(min = 12, max = 100, message = "New admin password must be at least 12 characters")
            String newPassword
    ) {}

    public record AdminProfile(
            Long id,
            String fullName,
            String email,
            String phone,
            String role,
            String status,
            String city,
            boolean mustChangePassword,
            Instant createdAt,
            long permissionVersion,
            java.util.List<ModeratorPermissionDtos.EffectiveModulePermissionDto> effectivePermissions
    ) {
        public AdminProfile(
                Long id,
                String fullName,
                String email,
                String phone,
                String role,
                String status,
                String city,
                boolean mustChangePassword,
                Instant createdAt
        ) {
            this(id, fullName, email, phone, role, status, city, mustChangePassword, createdAt, 1L, java.util.List.of());
        }
    }

    public record AdminSessionResponse(
            String accessToken,
            String refreshToken,
            String tokenType,
            String audience,
            AdminProfile admin
    ) {}
}
