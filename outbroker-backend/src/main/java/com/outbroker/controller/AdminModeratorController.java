package com.outbroker.controller;

import com.outbroker.common.ApiResponse;
import com.outbroker.dto.ModeratorPermissionDtos;
import com.outbroker.service.ModeratorPermissionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Dynamic Moderator & Permission Management Controller:
 *  - Moderator self-service routes: inspect own effective permissions, submit/list/cancel own requests.
 *  - Strictly ADMIN-only routes: create/activate/deactivate moderators, assign read-only modules,
 *    manage independent module flags, review/approve/reject requests, revoke permissions, and view audit logs.
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminModeratorController {

    private final ModeratorPermissionService permissionService;

    public AdminModeratorController(ModeratorPermissionService permissionService) {
        this.permissionService = permissionService;
    }

    // ── Moderator & Admin Self-Service Permission Endpoints ──────────────────

    @GetMapping("/permissions/my")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse<List<ModeratorPermissionDtos.EffectiveModulePermissionDto>>> getMyPermissions(
            Authentication authentication
    ) {
        Long actorId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Effective module permissions retrieved.",
                permissionService.getEffectivePermissions(actorId)
        ));
    }

    @GetMapping("/permission-requests/my")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse<List<ModeratorPermissionDtos.PermissionRequestDto>>> getMyPermissionRequests(
            Authentication authentication
    ) {
        Long actorId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Own permission requests retrieved.",
                permissionService.listOwnPermissionRequests(actorId)
        ));
    }

    @PostMapping("/permission-requests")
    @PreAuthorize("hasRole('MODERATOR')")
    public ResponseEntity<ApiResponse<ModeratorPermissionDtos.PermissionRequestDto>> submitPermissionRequest(
            @Valid @RequestBody ModeratorPermissionDtos.SubmitPermissionRequestDto request,
            Authentication authentication
    ) {
        Long moderatorId = (Long) authentication.getPrincipal();
        ModeratorPermissionDtos.PermissionRequestDto created =
                permissionService.submitPermissionRequest(moderatorId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Permission request submitted for Administrator review.", created));
    }

    @PatchMapping("/permission-requests/{requestId}/cancel")
    @PreAuthorize("hasRole('MODERATOR')")
    public ResponseEntity<ApiResponse<ModeratorPermissionDtos.PermissionRequestDto>> cancelOwnRequest(
            @PathVariable Long requestId,
            Authentication authentication
    ) {
        Long moderatorId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Permission request cancelled.",
                permissionService.cancelOwnPermissionRequest(moderatorId, requestId)
        ));
    }

    // ── Strictly ADMIN-Only Moderator & Permission Governance Endpoints ──────

    @GetMapping("/moderators/modules")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<ModeratorPermissionDtos.PermissionModuleDto>>> listModules() {
        return ResponseEntity.ok(ApiResponse.ok(
                "Permission modules catalog retrieved.",
                permissionService.listModules()
        ));
    }

    @GetMapping("/moderators")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<ModeratorPermissionDtos.ModeratorSummaryDto>>> listModerators() {
        return ResponseEntity.ok(ApiResponse.ok(
                "Moderators retrieved.",
                permissionService.listModerators()
        ));
    }

    @PostMapping("/moderators")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ModeratorPermissionDtos.ModeratorSummaryDto>> createModerator(
            @Valid @RequestBody ModeratorPermissionDtos.CreateModeratorRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        ModeratorPermissionDtos.ModeratorSummaryDto created =
                permissionService.createModerator(adminId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Moderator account created with READ-ONLY defaults.", created));
    }

    @GetMapping("/moderators/{moderatorId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ModeratorPermissionDtos.ModeratorDetailDto>> getModeratorDetail(
            @PathVariable Long moderatorId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Moderator details retrieved.",
                permissionService.getModeratorDetail(moderatorId)
        ));
    }

    @PatchMapping("/moderators/{moderatorId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ModeratorPermissionDtos.ModeratorSummaryDto>> updateModeratorStatus(
            @PathVariable Long moderatorId,
            @Valid @RequestBody ModeratorPermissionDtos.UpdateModeratorStatusRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Moderator status updated.",
                permissionService.updateModeratorStatus(adminId, moderatorId, request)
        ));
    }

    @PostMapping("/moderators/{moderatorId}/modules")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ModeratorPermissionDtos.EffectiveModulePermissionDto>> assignModuleReadOnly(
            @PathVariable Long moderatorId,
            @Valid @RequestBody ModeratorPermissionDtos.AssignModuleReadOnlyRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(
                        "Module assigned as READ-ONLY to moderator.",
                        permissionService.assignModuleReadOnly(adminId, moderatorId, request)
                ));
    }

    @PutMapping("/moderators/{moderatorId}/permissions/{moduleKey}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ModeratorPermissionDtos.EffectiveModulePermissionDto>> updateModulePermissions(
            @PathVariable Long moderatorId,
            @PathVariable String moduleKey,
            @Valid @RequestBody ModeratorPermissionDtos.UpdateModulePermissionsRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Moderator module permissions updated.",
                permissionService.updateModeratorModulePermissions(adminId, moderatorId, moduleKey, request)
        ));
    }

    @PostMapping("/moderators/{moderatorId}/permissions/revoke")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ModeratorPermissionDtos.EffectiveModulePermissionDto>> revokePermission(
            @PathVariable Long moderatorId,
            @Valid @RequestBody ModeratorPermissionDtos.RevokePermissionRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Moderator permission revoked.",
                permissionService.revokePermission(adminId, moderatorId, request)
        ));
    }

    @PostMapping("/moderators/{moderatorId}/permissions/revoke-all")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> revokeAllPermissions(
            @PathVariable Long moderatorId,
            @Valid @RequestBody ModeratorPermissionDtos.RevokeAllPermissionsRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        permissionService.revokeAllPermissions(adminId, moderatorId, request);
        return ResponseEntity.ok(ApiResponse.ok(
                "All moderator permissions and active sessions revoked.",
                null
        ));
    }

    @GetMapping("/moderators/{moderatorId}/audit-history")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<ModeratorPermissionDtos.PermissionAuditEntryDto>>> getAuditHistory(
            @PathVariable Long moderatorId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Moderator permission audit history retrieved.",
                permissionService.getModeratorAuditHistory(moderatorId)
        ));
    }

    @GetMapping("/permission-requests")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<ModeratorPermissionDtos.PermissionRequestDto>>> listAllRequests(
            @RequestParam(required = false, defaultValue = "ALL") String status
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Permission requests retrieved.",
                permissionService.listAllPermissionRequests(status)
        ));
    }

    @PatchMapping("/permission-requests/{requestId}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ModeratorPermissionDtos.PermissionRequestDto>> approveRequest(
            @PathVariable Long requestId,
            @Valid @RequestBody ModeratorPermissionDtos.ApprovePermissionRequestDto request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Permission request approved and granted.",
                permissionService.approvePermissionRequest(adminId, requestId, request)
        ));
    }

    @PatchMapping("/permission-requests/{requestId}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ModeratorPermissionDtos.PermissionRequestDto>> rejectRequest(
            @PathVariable Long requestId,
            @Valid @RequestBody ModeratorPermissionDtos.RejectPermissionRequestDto request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Permission request rejected.",
                permissionService.rejectPermissionRequest(adminId, requestId, request)
        ));
    }
}
