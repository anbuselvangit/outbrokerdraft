package com.outbroker.controller;

import com.outbroker.common.ApiResponse;
import com.outbroker.dto.AuthDtos;
import com.outbroker.service.CustomerAuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class CustomerAuthController {

    private final CustomerAuthService customerAuthService;

    public CustomerAuthController(CustomerAuthService customerAuthService) {
        this.customerAuthService = customerAuthService;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthDtos.AuthTokenResponse>> register(
            @Valid @RequestBody AuthDtos.RegisterRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Account created", customerAuthService.register(request)));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthDtos.AuthTokenResponse>> login(
            @Valid @RequestBody AuthDtos.LoginRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Signed in", customerAuthService.login(request)));
    }

    @PostMapping("/dev-login")
    public ResponseEntity<ApiResponse<AuthDtos.AuthTokenResponse>> devLogin(
            @Valid @RequestBody AuthDtos.DevLoginRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Signed in (Dev Mode)", customerAuthService.devQuickLogin(request)));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthDtos.AuthTokenResponse>> refresh(
            @Valid @RequestBody AuthDtos.RefreshTokenRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Session refreshed", customerAuthService.refresh(request)));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        customerAuthService.logout(userId);
        return ResponseEntity.ok(ApiResponse.ok("Signed out", null));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<AuthDtos.UserProfileResponse>> me(Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok("Customer profile", customerAuthService.getProfile(userId)));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<AuthDtos.PasswordResetInitResponse>> forgotPassword(
            @Valid @RequestBody AuthDtos.ForgotPasswordRequest request
    ) {
        AuthDtos.PasswordResetInitResponse response = customerAuthService.forgotPassword(request);
        return ResponseEntity.ok(ApiResponse.ok(response.message(), response));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @Valid @RequestBody AuthDtos.ResetPasswordRequest request
    ) {
        customerAuthService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.ok(
                "Password reset successfully. All previous sessions have been revoked; please sign in again.",
                null
        ));
    }

    @PostMapping("/email-otp/send")
    public ResponseEntity<ApiResponse<AuthDtos.OtpDispatchResponse>> sendEmailOtp(Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        AuthDtos.OtpDispatchResponse result = customerAuthService.sendEmailOtp(userId);
        return ResponseEntity.ok(ApiResponse.ok(result.message(), result));
    }

    @PostMapping("/email-otp/verify")
    public ResponseEntity<ApiResponse<AuthDtos.UserProfileResponse>> verifyEmailOtp(
            @Valid @RequestBody AuthDtos.VerifyEmailOtpRequest request,
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        AuthDtos.UserProfileResponse profile = customerAuthService.verifyEmailOtp(userId, request);
        return ResponseEntity.ok(ApiResponse.ok("Email address verified successfully.", profile));
    }

    @PostMapping("/phone-otp/send")
    public ResponseEntity<ApiResponse<AuthDtos.PhoneVerificationStatusResponse>> sendPhoneOtp(
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        AuthDtos.PhoneVerificationStatusResponse status = customerAuthService.sendPhoneOtp(userId);
        return ResponseEntity.ok(ApiResponse.ok(status.message(), status));
    }
}
