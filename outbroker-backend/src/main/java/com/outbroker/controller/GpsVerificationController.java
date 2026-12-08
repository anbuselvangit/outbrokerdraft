package com.outbroker.controller;

import com.outbroker.common.ApiResponse;
import com.outbroker.dto.VerificationDtos;
import com.outbroker.service.PhotoVerificationService;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Customer-facing live photo & GPS verification endpoints.
 * User identity is always extracted from the authenticated JWT principal, never from request fields.
 */
@RestController
@Validated
@RequestMapping("/api/v1/properties")
public class GpsVerificationController {

    private final PhotoVerificationService photoVerificationService;

    public GpsVerificationController(PhotoVerificationService photoVerificationService) {
        this.photoVerificationService = photoVerificationService;
    }

    @PostMapping("/{propertyId}/verification/challenge")
    public ResponseEntity<ApiResponse<VerificationDtos.ChallengeResponse>> createChallenge(
            @PathVariable Long propertyId,
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        VerificationDtos.ChallengeResponse challenge = photoVerificationService.issueChallenge(userId, propertyId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Single-use verification challenge issued.", challenge));
    }

    @PostMapping(value = "/{propertyId}/verify-photo-gps", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<VerificationDtos.VerificationUploadResult>> verifyPhotoGps(
            @PathVariable Long propertyId,
            @RequestPart("photo") MultipartFile photo,
            @RequestParam("latitude")
            @DecimalMin(value = "-90.0", message = "Latitude must be between -90 and 90")
            @DecimalMax(value = "90.0", message = "Latitude must be between -90 and 90")
            Double latitude,
            @RequestParam("longitude")
            @DecimalMin(value = "-180.0", message = "Longitude must be between -180 and 180")
            @DecimalMax(value = "180.0", message = "Longitude must be between -180 and 180")
            Double longitude,
            @RequestParam("accuracy") Double accuracy,
            @RequestParam("capturedAt") Long capturedAtEpochMillis,
            @RequestParam(value = "isMock", defaultValue = "false") boolean isMock,
            @RequestParam("nonce") String nonce,
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        VerificationDtos.VerificationUploadResult result = photoVerificationService.submitLivePhotoVerification(
                userId,
                propertyId,
                photo,
                latitude,
                longitude,
                accuracy,
                capturedAtEpochMillis,
                isMock,
                nonce
        );

        if (!result.passed()) {
            HttpStatus rejectionStatus = switch (result.resultCode()) {
                case "REJECTED_PHOTO_TOO_LARGE" -> HttpStatus.PAYLOAD_TOO_LARGE;
                case "REJECTED_INVALID_IMAGE" -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
                default -> HttpStatus.BAD_REQUEST;
            };
            return ResponseEntity.status(rejectionStatus)
                    .body(new ApiResponse<>(false, result.message(), result, null, java.time.Instant.now()));
        }

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(result.message(), result));
    }

    @GetMapping("/{propertyId}/verification/status")
    public ResponseEntity<ApiResponse<VerificationDtos.OwnerVerificationStatusDto>> getVerificationStatus(
            @PathVariable Long propertyId,
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        VerificationDtos.OwnerVerificationStatusDto status =
                photoVerificationService.getOwnerVerificationStatus(userId, propertyId);
        return ResponseEntity.ok(ApiResponse.ok("Verification status retrieved.", status));
    }
}
