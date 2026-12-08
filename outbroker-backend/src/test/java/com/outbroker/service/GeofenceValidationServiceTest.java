package com.outbroker.service;

import com.outbroker.storage.LocalPrivatePhotoStorageService;
import com.outbroker.storage.PrivatePhotoStorageConfig;
import com.outbroker.storage.PrivatePhotoStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for GeofenceValidationService (all 8 validation scenarios) and
 * PrivatePhotoStorageConfig (production fail-fast vs non-prod local fallback).
 */
class GeofenceValidationServiceTest {

    private final GeofenceValidationService service = new GeofenceValidationService();
    private static final double REG_LAT = 12.971600;
    private static final double REG_LNG = 77.594600;

    @Test
    void test01_insideGeofencePassesWithPendingAdminReview() {
        Instant now = Instant.now();
        var req = new GeofenceValidationService.GpsValidationRequest(
                REG_LAT, REG_LNG, 50.0, 20.0,
                12.971710, 77.594600, 8.5,
                false, false, false,
                now.minusSeconds(10), now, 120L,
                null, null, null
        );
        var result = service.validate(req);
        assertTrue(result.passed());
        assertEquals("PENDING_ADMIN_REVIEW", result.resultCode());
        assertNotNull(result.distanceMeters());
        assertTrue(result.distanceMeters() < 50.0);
        // Honest GPS phrasing (must not claim exact positioning)
        assertFalse(result.message().toLowerCase().contains("exact"));
    }

    @Test
    void test02_outsideGeofenceIsRejected() {
        Instant now = Instant.now();
        var req = new GeofenceValidationService.GpsValidationRequest(
                REG_LAT, REG_LNG, 50.0, 20.0,
                12.973000, 77.594600, 7.0,
                false, false, false,
                now.minusSeconds(5), now, 120L,
                null, null, null
        );
        var result = service.validate(req);
        assertFalse(result.passed());
        assertEquals("REJECTED_OUTSIDE_GEOFENCE", result.resultCode());
        assertTrue(result.distanceMeters() > 50.0);
    }

    @Test
    void test03_poorAccuracyExceedingConfiguredThresholdIsRejected() {
        Instant now = Instant.now();
        var req = new GeofenceValidationService.GpsValidationRequest(
                REG_LAT, REG_LNG, 50.0, 20.0,
                12.971605, 77.594605, 34.5,
                false, false, false,
                now.minusSeconds(5), now, 120L,
                null, null, null
        );
        var result = service.validate(req);
        assertFalse(result.passed());
        assertEquals("REJECTED_POOR_ACCURACY", result.resultCode());
    }

    @Test
    void test04_mockGpsIsRejected() {
        Instant now = Instant.now();
        var req = new GeofenceValidationService.GpsValidationRequest(
                REG_LAT, REG_LNG, 50.0, 20.0,
                REG_LAT, REG_LNG, 5.0,
                true, false, false,
                now.minusSeconds(3), now, 120L,
                null, null, null
        );
        var result = service.validate(req);
        assertFalse(result.passed());
        assertEquals("REJECTED_MOCK_GPS", result.resultCode());
    }

    @Test
    void test05_staleFixOlderThanTwoMinutesIsRejected() {
        Instant now = Instant.now();
        var req = new GeofenceValidationService.GpsValidationRequest(
                REG_LAT, REG_LNG, 50.0, 20.0,
                REG_LAT, REG_LNG, 6.0,
                false, false, false,
                now.minusSeconds(185), now, 120L,
                null, null, null
        );
        var result = service.validate(req);
        assertFalse(result.passed());
        assertEquals("REJECTED_STALE_FIX", result.resultCode());
    }

    @Test
    void test06_replayedNonceIsRejected() {
        Instant now = Instant.now();
        var req = new GeofenceValidationService.GpsValidationRequest(
                REG_LAT, REG_LNG, 50.0, 20.0,
                REG_LAT, REG_LNG, 6.0,
                false, true, false,
                now.minusSeconds(5), now, 120L,
                null, null, null
        );
        var result = service.validate(req);
        assertFalse(result.passed());
        assertEquals("REJECTED_INVALID_NONCE", result.resultCode());
    }

    @Test
    void test07_duplicatePhotoHashIsRejected() {
        Instant now = Instant.now();
        var req = new GeofenceValidationService.GpsValidationRequest(
                REG_LAT, REG_LNG, 50.0, 20.0,
                REG_LAT, REG_LNG, 6.0,
                false, false, true,
                now.minusSeconds(5), now, 120L,
                null, null, null
        );
        var result = service.validate(req);
        assertFalse(result.passed());
        assertEquals("REJECTED_REUSED_PHOTO", result.resultCode());
    }

    @Test
    void test08_suspiciousImpossibleJumpIsRejected() {
        Instant now = Instant.now();
        // Prior attempt ~10km away just 10 seconds ago (~1000 m/s >> 45 m/s ceiling)
        var req = new GeofenceValidationService.GpsValidationRequest(
                REG_LAT, REG_LNG, 50.0, 20.0,
                REG_LAT, REG_LNG, 6.0,
                false, false, false,
                now.minusSeconds(2), now, 120L,
                12.880000, 77.594600, 10L
        );
        var result = service.validate(req);
        assertFalse(result.passed());
        assertEquals("REJECTED_SUSPICIOUS_JUMP", result.resultCode());
    }

    @Test
    void test09_productionProfileFailsStartupFastWithoutS3Credentials(@TempDir Path tempDir) {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () ->
                PrivatePhotoStorageConfig.buildStorageService(
                        true, "", "", "", "", "", true, tempDir.toString()
                )
        );
        assertTrue(ex.getMessage().contains("OUTBROKER_S3_BUCKET"));
        assertTrue(ex.getMessage().contains("strictly disabled in production"));

        // Non-prod profile cleanly falls back to confined local private storage
        PrivatePhotoStorageService devStorage = PrivatePhotoStorageConfig.buildStorageService(
                false, "", "", "", "", "", true, tempDir.toString()
        );
        assertInstanceOf(LocalPrivatePhotoStorageService.class, devStorage);
    }
}
