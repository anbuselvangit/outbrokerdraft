package com.outbroker.controller;

import com.outbroker.common.ApiExceptions;
import com.outbroker.common.ApiResponse;
import com.outbroker.entity.GpsVerificationLog;
import com.outbroker.entity.Property;
import com.outbroker.repository.GpsVerificationLogRepository;
import com.outbroker.repository.PropertyRepository;
import com.outbroker.service.GeofenceValidationService;
import com.outbroker.service.GeofenceValidationService.GpsValidationRequest;
import com.outbroker.service.GeofenceValidationService.GpsValidationResult;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Hardened server-side GPS geofence & live photo verification endpoint.
 * Loads authoritative property coordinates from PostgreSQL, enforces ownership,
 * and persists every attempt to immutable gps_verification_logs.
 */
@RestController
@RequestMapping("/api/v1/properties")
public class GpsVerificationController {

    private static final double DEFAULT_MAX_ACCURACY_METERS = 20.0;

    private final GeofenceValidationService geofenceValidationService;
    private final PropertyRepository propertyRepository;
    private final GpsVerificationLogRepository gpsLogRepository;

    public GpsVerificationController(
            GeofenceValidationService geofenceValidationService,
            PropertyRepository propertyRepository,
            GpsVerificationLogRepository gpsLogRepository
    ) {
        this.geofenceValidationService = geofenceValidationService;
        this.propertyRepository = propertyRepository;
        this.gpsLogRepository = gpsLogRepository;
    }

    public record VerifyPhotoGpsPayload(
            Double capturedLat,
            Double capturedLng,
            Double accuracyMeters,
            boolean isMockLocation,
            String captureNonce
    ) {}

    @PostMapping("/{propertyId}/verify-photo-gps")
    @Transactional
    public ResponseEntity<ApiResponse<GpsValidationResult>> verifyPhotoGps(
            @PathVariable Long propertyId,
            @Valid @RequestBody VerifyPhotoGpsPayload payload,
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        Property property = propertyRepository.findById(propertyId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property not found."));

        if (!property.getOwnerId().equals(userId)) {
            throw new ApiExceptions.ForbiddenOperationException("Only the property owner can submit GPS verification.");
        }

        // Authoritative coordinates & geofence radius come strictly from PostgreSQL, never client input
        GpsValidationResult result = geofenceValidationService.validate(
                new GpsValidationRequest(
                        property.getLatitude(),
                        property.getLongitude(),
                        property.getGeofenceRadiusMeters(),
                        DEFAULT_MAX_ACCURACY_METERS,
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

        GpsVerificationLog auditLog = new GpsVerificationLog();
        auditLog.setPropertyId(property.getId());
        auditLog.setUserId(userId);
        auditLog.setRegisteredLat(property.getLatitude());
        auditLog.setRegisteredLng(property.getLongitude());
        auditLog.setCapturedLat(payload.capturedLat());
        auditLog.setCapturedLng(payload.capturedLng());
        auditLog.setDistanceMeters(result.distanceMeters());
        auditLog.setGeofenceRadiusMeters(property.getGeofenceRadiusMeters());
        auditLog.setAccuracyMeters(payload.accuracyMeters() != null ? payload.accuracyMeters().floatValue() : null);
        auditLog.setAccuracyThresholdMeters((float) DEFAULT_MAX_ACCURACY_METERS);
        auditLog.setMockDetected(payload.isMockLocation());
        auditLog.setResult(result.resultCode());
        auditLog.setReason(result.message());
        gpsLogRepository.save(auditLog);

        if (result.passed() && !property.isLocationVerified()) {
            property.setLocationVerified(true);
            propertyRepository.save(property);
        }

        if (!result.passed()) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                    .body(ApiResponse.ok(result.message(), result));
        }
        return ResponseEntity.ok(ApiResponse.ok(result.message(), result));
    }
}
