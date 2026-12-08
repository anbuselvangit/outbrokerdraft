package com.outbroker.controller;

import com.outbroker.common.ApiResponse;
import com.outbroker.dto.PropertyDtos;
import com.outbroker.service.AdminPropertyApprovalService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Protected Admin & Dynamic Moderator REST Controller for Dashboard KPIs, Property Review Queue,
 * Document Verification, and Permanent Approval History.
 * Approval, rejection, change-request, and document verification remain strictly ADMIN-only.
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminApprovalController {

    private final AdminPropertyApprovalService approvalService;

    public AdminApprovalController(AdminPropertyApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @GetMapping("/dashboard/summary")
    @PreAuthorize("@perm.can(authentication, 'DASHBOARD_OVERVIEW', 'READ')")
    public ResponseEntity<ApiResponse<PropertyDtos.AdminDashboardSummaryResponse>> getDashboardSummary() {
        return ResponseEntity.ok(ApiResponse.ok(
                "Dashboard statistics retrieved",
                approvalService.getDashboardSummary()
        ));
    }

    @GetMapping("/properties")
    @PreAuthorize("@perm.can(authentication, 'PROPERTY_QUEUE', 'READ')")
    public ResponseEntity<ApiResponse<PropertyDtos.PagedResponse<PropertyDtos.ApprovalQueueItemDto>>> getApprovalQueue(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String propertyType,
            @RequestParam(required = false) String documentStatus,
            @RequestParam(required = false) Long assignedAdminId,
            @RequestParam(required = false) Integer minWaitingHours,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant submittedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant submittedTo,
            @RequestParam(defaultValue = "oldest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Property approval queue retrieved",
                approvalService.getApprovalQueue(
                        search, status, propertyType, documentStatus, assignedAdminId,
                        minWaitingHours, submittedFrom, submittedTo, sort, page, size
                )
        ));
    }

    @GetMapping("/properties/{propertyId}")
    @PreAuthorize("@perm.can(authentication, 'PROPERTY_QUEUE', 'READ')")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> getPropertyDetail(
            @PathVariable Long propertyId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Property review details retrieved",
                approvalService.getPropertyReviewDetail(propertyId)
        ));
    }

    @PatchMapping("/properties/{propertyId}/start-review")
    @PreAuthorize("@perm.can(authentication, 'PROPERTY_QUEUE', 'WRITE')")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> startReview(
            @PathVariable Long propertyId,
            @RequestBody(required = false) PropertyDtos.AdminDecisionRequest request,
            Authentication authentication
    ) {
        Long actorId = (Long) authentication.getPrincipal();
        Long expectedVersion = request != null ? request.expectedVersion() : null;
        return ResponseEntity.ok(ApiResponse.ok(
                "Property moved to UNDER_REVIEW",
                approvalService.startReview(propertyId, actorId, expectedVersion)
        ));
    }

    @PatchMapping("/properties/{propertyId}/assign")
    @PreAuthorize("@perm.can(authentication, 'PROPERTY_QUEUE', 'EDIT')")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> assignAdmin(
            @PathVariable Long propertyId,
            @RequestBody(required = false) PropertyDtos.AssignAdminRequest request,
            Authentication authentication
    ) {
        Long actorId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Review assignment updated",
                approvalService.assignAdmin(propertyId, actorId, request)
        ));
    }

    @PatchMapping("/properties/{propertyId}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> approveProperty(
            @PathVariable Long propertyId,
            @RequestBody(required = false) PropertyDtos.AdminDecisionRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Property approved and published",
                approvalService.approveProperty(propertyId, adminId, request)
        ));
    }

    @PatchMapping("/properties/{propertyId}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> rejectProperty(
            @PathVariable Long propertyId,
            @RequestBody PropertyDtos.AdminDecisionRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Property rejected",
                approvalService.rejectProperty(propertyId, adminId, request)
        ));
    }

    @PatchMapping("/properties/{propertyId}/request-changes")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> requestChanges(
            @PathVariable Long propertyId,
            @RequestBody PropertyDtos.AdminDecisionRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Changes requested from submitter",
                approvalService.requestChanges(propertyId, adminId, request)
        ));
    }

    @PatchMapping("/properties/{propertyId}/suspend")
    @PreAuthorize("@perm.can(authentication, 'PROPERTY_QUEUE', 'MODIFY')")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> suspendProperty(
            @PathVariable Long propertyId,
            @RequestBody PropertyDtos.AdminDecisionRequest request,
            Authentication authentication
    ) {
        Long actorId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Property suspended",
                approvalService.suspendProperty(propertyId, actorId, request)
        ));
    }

    @PatchMapping("/properties/{propertyId}/reactivate")
    @PreAuthorize("@perm.can(authentication, 'PROPERTY_QUEUE', 'MODIFY')")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> reactivateProperty(
            @PathVariable Long propertyId,
            @RequestBody(required = false) PropertyDtos.AdminDecisionRequest request,
            Authentication authentication
    ) {
        Long actorId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Property reactivated for approval review",
                approvalService.reactivateProperty(propertyId, actorId, request)
        ));
    }

    @DeleteMapping("/properties/{propertyId}")
    @PreAuthorize("@perm.can(authentication, 'PROPERTY_QUEUE', 'DELETE')")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> softDeleteProperty(
            @PathVariable Long propertyId,
            @RequestBody PropertyDtos.AdminDecisionRequest request,
            Authentication authentication
    ) {
        Long actorId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Property soft-deleted (immutable audit history preserved)",
                approvalService.softDeleteProperty(propertyId, actorId, request)
        ));
    }

    @GetMapping("/properties/{propertyId}/history")
    @PreAuthorize("@perm.can(authentication, 'PROPERTY_QUEUE', 'READ')")
    public ResponseEntity<ApiResponse<List<PropertyDtos.ApprovalHistoryEntryDto>>> getApprovalHistory(
            @PathVariable Long propertyId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Approval history retrieved",
                approvalService.getApprovalHistory(propertyId)
        ));
    }

    @GetMapping("/documents/{documentId}/access")
    @PreAuthorize("@perm.can(authentication, 'PROPERTY_QUEUE', 'READ')")
    public ResponseEntity<ApiResponse<PropertyDtos.SignedDocumentAccessDto>> getDocumentAccess(
            @PathVariable Long documentId,
            Authentication authentication
    ) {
        Long actorId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Short-lived signed document access generated",
                approvalService.generateSignedDocumentAccess(documentId, actorId)
        ));
    }

    @PatchMapping("/documents/{documentId}/verify")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyDocumentDto>> verifyDocument(
            @PathVariable Long documentId,
            @RequestBody(required = false) PropertyDtos.DocumentDecisionRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Document verified",
                approvalService.updateDocumentStatus(documentId, adminId, "VERIFIED", request)
        ));
    }

    @PatchMapping("/documents/{documentId}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyDocumentDto>> rejectDocument(
            @PathVariable Long documentId,
            @RequestBody PropertyDtos.DocumentDecisionRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Document rejected",
                approvalService.updateDocumentStatus(documentId, adminId, "REJECTED", request)
        ));
    }

    @PatchMapping("/documents/{documentId}/request-resubmission")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyDocumentDto>> requestDocumentResubmission(
            @PathVariable Long documentId,
            @RequestBody PropertyDtos.DocumentDecisionRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Document resubmission requested",
                approvalService.updateDocumentStatus(documentId, adminId, "RESUBMISSION_REQUIRED", request)
        ));
    }
}
