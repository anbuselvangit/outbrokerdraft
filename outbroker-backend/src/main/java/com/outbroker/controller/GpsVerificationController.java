package com.outbroker.controller;

import com.outbroker.common.ApiResponse;
import com.outbroker.service.GeofenceValidationService;
import com.outbroker.service.GeofenceValidationService.GpsValidationRequest;
import com.outbroker.service.GeofenceValidationService.GpsValidationResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller exposing server-side GPS geofence & live photo capture validation.
 */
@RestController
@RequestMapping("/api/v1/properties")
public class GpsVerificationController {

    private final GeofenceValidationService geofenceValidationService;

    public GpsVerificationController(GeofenceValidationService geofenceValidationService) {
        this.geofenceValidationService = geofenceValidationService;
    }

    public record VerifyPhotoGpsPayload(
            @NotNull Double registeredLat,
            @NotNull Double registeredLng,
            Double geofenceRadiusMeters,
            Double maxAccuracyMeters,
            Double capturedLat,
            Double capturedLng,
            Double accuracyMeters,
            boolean isMockLocation,
            String captureNonce
    ) {}

    @PostMapping("/{propertyId}/verify-photo-gps")
    public ResponseEntity<ApiResponse<GpsValidationResult>> verifyPhotoGps(
            @PathVariable Long propertyId,
            @Valid @RequestBody VerifyPhotoGpsPayload payload
    ) {
        GpsValidationResult result = geofenceValidationService.validate(
                new GpsValidationRequest(
                        payload.registeredLat(),
                        payload.registeredLng(),
                        payload.geofenceRadiusMeters(),
                        payload.maxAccuracyMeters(),
                        payload.capturedLat(),
                        payload.capturedLng(),
                        payload.accuracyMeters(),
                        payload.isMockLocation(),
                        false,
                        null,
                        null,
                        null
                )
        );
        if (!result.passed()) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                    .body(ApiResponse.ok(result.message(), result));
        }
        return ResponseEntity.ok(ApiResponse.ok(result.message(), result));
    }
}
