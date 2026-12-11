package com.outbroker.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AuthDtos {
    private AuthDtos() {}

    public static final String CUSTOMER_PASSWORD_REGEX = "^(?=.*[A-Za-z])(?=.*\\d).{8,100}$";
    public static final String CUSTOMER_PASSWORD_MESSAGE =
            "Password must be at least 8 characters and contain at least one letter and one digit";

    public record RegisterRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
            String fullName,

            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            @Size(max = 160)
            String email,

            @NotBlank(message = "Phone number is required")
            @Pattern(regexp = "^[+]?[0-9\\s-]{10,20}$", message = "Enter a valid 10-digit phone number")
            String phone,

            @NotBlank(message = "Password is required")
            @Size(min = 8, max = 100, message = CUSTOMER_PASSWORD_MESSAGE)
            @Pattern(regexp = CUSTOMER_PASSWORD_REGEX, message = CUSTOMER_PASSWORD_MESSAGE)
            String password,

            @NotBlank(message = "Role is required")
            String role,

            @Size(max = 80)
            String city
    ) {}

    public record LoginRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email,

            @NotBlank(message = "Password is required")
            String password
    ) {}

    public record DevLoginRequest(
            @NotBlank(message = "Email is required")
            @Size(max = 160)
            String email,

            @NotBlank(message = "Password is required")
            @Size(max = 100)
            String password,

            String role,

            @Size(max = 120)
            String fullName
    ) {}

    public record RefreshTokenRequest(
            @NotBlank(message = "Refresh token is required")
            String refreshToken
    ) {}

    public record LogoutRequest(
            String refreshToken
    ) {}

    public record ForgotPasswordRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email
    ) {}

    public record ResetPasswordRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email,

            @JsonAlias("code")
            @NotBlank(message = "Verification code is required")
            @Pattern(regexp = "^[0-9]{6}$", message = "Reset code must be 6 digits")
            String resetCode,

            @NotBlank(message = "New password is required")
            @Size(min = 8, max = 100, message = CUSTOMER_PASSWORD_MESSAGE)
            @Pattern(regexp = CUSTOMER_PASSWORD_REGEX, message = CUSTOMER_PASSWORD_MESSAGE)
            String newPassword
    ) {}

    public record VerifyEmailOtpRequest(
            @JsonAlias("code")
            @NotBlank(message = "Verification code is required")
            @Pattern(regexp = "^[0-9]{6}$", message = "OTP code must be 6 digits")
            String otpCode
    ) {}

    public record UpdateProfileRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
            String fullName,

            @NotBlank(message = "Phone number is required")
            @Pattern(regexp = "^[+]?[0-9\\s-]{10,20}$", message = "Enter a valid 10-digit phone number")
            String phone,

            @NotBlank(message = "City is required")
            @Size(min = 2, max = 80, message = "City must be between 2 and 80 characters")
            String city
    ) {}

    public record ChangePasswordRequest(
            @NotBlank(message = "Current password is required")
            String currentPassword,

            @NotBlank(message = "New password is required")
            @Size(min = 8, max = 100, message = CUSTOMER_PASSWORD_MESSAGE)
            @Pattern(regexp = CUSTOMER_PASSWORD_REGEX, message = CUSTOMER_PASSWORD_MESSAGE)
            String newPassword
    ) {}

    public record UserProfileResponse(
            Long id,
            String fullName,
            String email,
            String phone,
            String role,
            String status,
            String city,
            boolean emailVerified,
            boolean phoneVerified,
            Instant createdAt
    ) {}

    public record AuthTokenResponse(
            String accessToken,
            String refreshToken,
            String tokenType,
            UserProfileResponse user,
            boolean smsProviderConfigured,
            String phoneVerificationNote
    ) {
        public AuthTokenResponse(
                String accessToken,
                String refreshToken,
                String tokenType,
                UserProfileResponse user
        ) {
            this(accessToken, refreshToken, tokenType, user, false, null);
        }
    }

    public record PasswordResetInitResponse(
            String message,
            long expiresInSeconds
    ) {}

    public record OtpDispatchResponse(
            String message,
            boolean delivered,
            boolean providerConfigured,
            long expiresInSeconds
    ) {}

    public record PhoneVerificationStatusResponse(
            boolean phoneVerified,
            boolean smsProviderConfigured,
            String message
    ) {}
}
