package com.outbroker.controller;

import com.outbroker.common.ApiResponse;
import com.outbroker.dto.VerificationDtos;
import com.outbroker.service.PhotoVerificationService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Strict single-ADMIN verification review & authenticated private photo streaming endpoints.
 * No moderator or customer access is permitted; non-ADMIN callers receive HTTP 403.
 */
@RestController
@RequestMapping("/api/v1/admin/verifications")
@PreAuthorize("hasRole('ADMIN')")
public class AdminVerificationController {

    private final PhotoVerificationService photoVerificationService;

    public AdminVerificationController(PhotoVerificationService photoVerificationService) {
        this.photoVerificationService = photoVerificationService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<VerificationDtos.AdminVerificationSubmissionDto>>> listSubmissions(
            @RequestParam(required = false, defaultValue = "ALL") String status
    ) {
        List<VerificationDtos.AdminVerificationSubmissionDto> submissions =
                photoVerificationService.listSubmissionsForAdmin(status);
        return ResponseEntity.ok(ApiResponse.ok("Verification submissions retrieved.", submissions));
    }

    @GetMapping("/{submissionId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<VerificationDtos.AdminVerificationSubmissionDto>> getSubmission(
            @PathVariable Long submissionId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Verification submission details retrieved.",
                photoVerificationService.getSubmissionDetailForAdmin(submissionId)
        ));
    }

    @GetMapping(value = "/{submissionId}/photo", produces = MediaType.IMAGE_JPEG_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> streamPrivatePhoto(
            @PathVariable Long submissionId,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        byte[] jpegBytes = photoVerificationService.loadSubmissionPhotoForAdmin(submissionId, adminId);

        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff")
                .body(jpegBytes);
    }

    @PatchMapping("/{submissionId}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<VerificationDtos.AdminVerificationSubmissionDto>> approveSubmission(
            @PathVariable Long submissionId,
            @RequestBody(required = false) VerificationDtos.VerificationDecisionRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        String note = request != null ? request.note() : null;
        return ResponseEntity.ok(ApiResponse.ok(
                "Verification submission approved and property location marked verified.",
                photoVerificationService.approveSubmission(submissionId, adminId, note)
        ));
    }

    @PatchMapping("/{submissionId}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<VerificationDtos.AdminVerificationSubmissionDto>> rejectSubmission(
            @PathVariable Long submissionId,
            @RequestBody(required = false) VerificationDtos.VerificationDecisionRequest request,
            Authentication authentication
    ) {
        Long adminId = (Long) authentication.getPrincipal();
        String reason = request != null ? request.note() : null;
        return ResponseEntity.ok(ApiResponse.ok(
                "Verification submission rejected; owner has been notified to recapture.",
                photoVerificationService.rejectSubmission(submissionId, adminId, reason)
        ));
    }
}
