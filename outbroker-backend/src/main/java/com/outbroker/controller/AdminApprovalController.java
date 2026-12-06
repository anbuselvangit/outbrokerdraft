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
 * Protected Admin REST Controller for Dashboard KPIs, Property Approval Queue,
 * Property Review Workflow, Document Verification, and Permanent Approval History.
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminApprovalController {

    private final AdminPropertyApprovalService approvalService;

    public AdminApprovalController(AdminPropertyApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @GetMapping("/dashboard/summary")
    public ResponseEntity<ApiResponse<PropertyDtos.AdminDashboardSummaryResponse>> getDashboardSummary() {
        return ResponseEntity.ok(ApiResponse.ok(
                "Dashboard statistics retrieved",
                approvalService.getDashboardSummary()
        ));
    }

    @GetMapping("/properties")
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
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> getPropertyDetail(
            @PathVariable Long propertyId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Property review details retrieved",
                approvalService.getPropertyReviewDetail(propertyId)
        ));
    }

    @PatchMapping("/properties/{propertyId}/start-review")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> startReview(
            @PathVariable Long propertyId,
            @RequestBody(required = false) PropertyDtos.AdminDecisionRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        Long expectedVersion = request != null ? request.expectedVersion() : null;
        return ResponseEntity.ok(ApiResponse.ok(
                "Property moved to UNDER_REVIEW",
                approvalService.startReview(propertyId, adminId, expectedVersion)
        ));
    }

    @PatchMapping("/properties/{propertyId}/assign")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> assignAdmin(
            @PathVariable Long propertyId,
            @RequestBody(required = false) PropertyDtos.AssignAdminRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Administrator assignment updated",
                approvalService.assignAdmin(propertyId, adminId, request)
        ));
    }

    @PatchMapping("/properties/{propertyId}/approve")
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
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> suspendProperty(
            @PathVariable Long propertyId,
            @RequestBody PropertyDtos.AdminDecisionRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Property suspended",
                approvalService.suspendProperty(propertyId, adminId, request)
        ));
    }

    @PatchMapping("/properties/{propertyId}/reactivate")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> reactivateProperty(
            @PathVariable Long propertyId,
            @RequestBody(required = false) PropertyDtos.AdminDecisionRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Property reactivated for approval review",
                approvalService.reactivateProperty(propertyId, adminId, request)
        ));
    }

    @DeleteMapping("/properties/{propertyId}")
    public ResponseEntity<ApiResponse<PropertyDtos.PropertyReviewDetailDto>> softDeleteProperty(
            @PathVariable Long propertyId,
            @RequestBody PropertyDtos.AdminDecisionRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Property soft-deleted (immutable audit history preserved)",
                approvalService.softDeleteProperty(propertyId, adminId, request)
        ));
    }

    @GetMapping("/properties/{propertyId}/history")
    public ResponseEntity<ApiResponse<List<PropertyDtos.ApprovalHistoryEntryDto>>> getApprovalHistory(
            @PathVariable Long propertyId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Approval history retrieved",
                approvalService.getApprovalHistory(propertyId)
        ));
    }

    @GetMapping("/documents/{documentId}/access")
    public ResponseEntity<ApiResponse<PropertyDtos.SignedDocumentAccessDto>> getDocumentAccess(
            @PathVariable Long documentId,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.ok(
                "Short-lived signed document access generated",
                approvalService.generateSignedDocumentAccess(documentId, adminId)
        ));
    }

    @PatchMapping("/documents/{documentId}/verify")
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
