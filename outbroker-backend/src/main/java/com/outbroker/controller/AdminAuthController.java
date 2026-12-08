package com.outbroker.controller;

import com.outbroker.common.ApiResponse;
import com.outbroker.dto.AdminAuthDtos;
import com.outbroker.dto.AuthDtos;
import com.outbroker.service.AdminAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/auth")
public class AdminAuthController {

    private final AdminAuthService adminAuthService;

    public AdminAuthController(AdminAuthService adminAuthService) {
        this.adminAuthService = adminAuthService;
    }

    @GetMapping("/setup-status")
    public ResponseEntity<ApiResponse<AdminAuthDtos.SetupStatusResponse>> getSetupStatus() {
        return ResponseEntity.ok(ApiResponse.ok("Admin setup status retrieved", adminAuthService.getSetupStatus()));
    }

    @PostMapping("/setup")
    public ResponseEntity<ApiResponse<AdminAuthDtos.AdminSessionResponse>> claimInitialAdmin(
            @Valid @RequestBody AdminAuthDtos.InitialAdminSetupRequest request,
            @RequestHeader(value = "X-Admin-Setup-Secret", required = false) String setupSecret
    ) {
        AdminAuthDtos.AdminSessionResponse session = adminAuthService.claimInitialAdmin(request, setupSecret);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Initial administrator account created and signed in", session));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AdminAuthDtos.AdminSessionResponse>> login(
            @Valid @RequestBody AuthDtos.LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        String cfEmail = (String) httpRequest.getAttribute("cf.access.email");
        return ResponseEntity.ok(ApiResponse.ok(
                "Administrator signed in",
                adminAuthService.loginAdmin(request, cfEmail)
        ));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AdminAuthDtos.AdminSessionResponse>> refresh(
            @Valid @RequestBody AuthDtos.RefreshTokenRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Admin session refreshed", adminAuthService.refreshAdminSession(request)));
    }

    @PostMapping("/logout")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse<Void>> logout(
            Authentication authentication,
            @RequestBody(required = false) AuthDtos.LogoutRequest request
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        String token = request != null ? request.refreshToken() : null;
        adminAuthService.logoutAdmin(adminId, token);
        return ResponseEntity.ok(ApiResponse.ok("Portal account signed out", null));
    }

    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse<AdminAuthDtos.AdminProfile>> me(Authentication authentication) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok("Active portal profile", adminAuthService.getAuthenticatedAdmin(adminId)));
    }

    @PostMapping("/change-password")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse<AdminAuthDtos.AdminSessionResponse>> changePassword(
            Authentication authentication,
            @Valid @RequestBody AdminAuthDtos.ChangePasswordRequest request
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        AdminAuthDtos.AdminSessionResponse rotated = adminAuthService.changeAdminPassword(adminId, request);
        return ResponseEntity.ok(ApiResponse.ok(
                "Password updated and all previous sessions revoked",
                rotated
        ));
    }
}
