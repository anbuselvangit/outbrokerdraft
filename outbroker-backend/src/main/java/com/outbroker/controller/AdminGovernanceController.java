package com.outbroker.controller;

import com.outbroker.common.ApiResponse;
import com.outbroker.dto.AdminGovernanceDtos;
import com.outbroker.dto.PropertyDtos;
import com.outbroker.service.AdminGovernanceService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Protected Admin Governance Controller powering Modules 7–11:
 * - User Management (/api/v1/admin/users)
 * - Reported Properties (/api/v1/admin/reports)
 * - Analytics (/api/v1/admin/analytics)
 * - Admin Activity Logs (/api/v1/admin/activity-logs)
 * - System Settings (/api/v1/admin/settings)
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminGovernanceController {

    private final AdminGovernanceService governanceService;

    public AdminGovernanceController(AdminGovernanceService governanceService) {
        this.governanceService = governanceService;
    }

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<PropertyDtos.PagedResponse<AdminGovernanceDtos.AdminUserRowDto>>> listUsers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Users retrieved",
                governanceService.listUsers(search, role, status, page, size)
        ));
    }

    @PatchMapping("/users/{userId}/status")
    public ResponseEntity<ApiResponse<AdminGovernanceDtos.AdminUserRowDto>> updateUserStatus(
            @PathVariable Long userId,
            @RequestBody AdminGovernanceDtos.UpdateUserStatusRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "User status updated",
                governanceService.updateUserStatus(userId, adminId, request)
        ));
    }

    @GetMapping("/reports")
    public ResponseEntity<ApiResponse<PropertyDtos.PagedResponse<AdminGovernanceDtos.PropertyReportRowDto>>> listReports(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Property reports retrieved",
                governanceService.listReports(status, page, size)
        ));
    }

    @PatchMapping("/reports/{reportId}/resolve")
    public ResponseEntity<ApiResponse<AdminGovernanceDtos.PropertyReportRowDto>> resolveReport(
            @PathVariable Long reportId,
            @RequestBody AdminGovernanceDtos.ResolveReportRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Property report updated",
                governanceService.resolveReport(reportId, adminId, request)
        ));
    }

    @GetMapping("/analytics")
    public ResponseEntity<ApiResponse<AdminGovernanceDtos.AdminAnalyticsResponse>> getAnalytics() {
        return ResponseEntity.ok(ApiResponse.ok(
                "Platform analytics retrieved",
                governanceService.getAnalytics()
        ));
    }

    @GetMapping("/activity-logs")
    public ResponseEntity<ApiResponse<PropertyDtos.PagedResponse<AdminGovernanceDtos.AdminActivityLogRowDto>>> listActivityLogs(
            @RequestParam(required = false) String actionType,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Admin activity logs retrieved",
                governanceService.listActivityLogs(actionType, targetType, search, page, size)
        ));
    }

    @GetMapping("/settings")
    public ResponseEntity<ApiResponse<List<AdminGovernanceDtos.SystemSettingDto>>> listSettings() {
        return ResponseEntity.ok(ApiResponse.ok(
                "System settings retrieved",
                governanceService.listSettings()
        ));
    }

    @PutMapping("/settings/{key}")
    public ResponseEntity<ApiResponse<AdminGovernanceDtos.SystemSettingDto>> updateSetting(
            @PathVariable String key,
            @RequestBody AdminGovernanceDtos.UpdateSystemSettingRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "System setting updated",
                governanceService.updateSetting(key, adminId, request)
        ));
    }
}
