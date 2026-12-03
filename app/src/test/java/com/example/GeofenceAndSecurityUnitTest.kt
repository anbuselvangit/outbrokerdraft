package com.example

import com.example.data.model.GpsVerificationLogEntity
import com.example.data.model.GpsVerificationResult
import com.example.data.model.ListingPurpose
import com.example.data.model.PropertyEntity
import com.example.data.repository.DeviceGpsReading
import com.example.data.repository.GeofenceEngine
import com.example.data.repository.SecurityUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for OUTBROKER GPS Geofencing, Anti-Spoofing, Password Security,
 * Critical-Edit Re-Approval Governance, and Duplicate Listing Detection.
 * Executes deterministically offline with zero external Maven/Android framework downloads.
 */
class GeofenceAndSecurityUnitTest {

    private val propLat = 12.971600
    private val propLng = 77.594600

    @Test
    fun gpsPhotoInsideGeofencePassesWithGoodAccuracy() {
        val eval = GeofenceEngine.evaluateLocation(
            registeredLat = propLat,
            registeredLng = propLng,
            geofenceRadiusMeters = 50.0,
            maxAccuracyMeters = 20.0f,
            permissionGranted = true,
            reading = DeviceGpsReading(12.971710, 77.594600, accuracyMeters = 8.5f, isMock = false)
        )
        assertTrue(eval.passed)
        assertEquals(GpsVerificationResult.VERIFIED, eval.result)
        assertNotNull(eval.distanceMeters)
        assertTrue(eval.distanceMeters!! in 10.0..15.0)
    }

    @Test
    fun gpsPhotoOutsideGeofenceIsRejected() {
        val eval = GeofenceEngine.evaluateLocation(
            registeredLat = propLat,
            registeredLng = propLng,
            geofenceRadiusMeters = 50.0,
            maxAccuracyMeters = 20.0f,
            permissionGranted = true,
            reading = DeviceGpsReading(12.973000, 77.594600, accuracyMeters = 7.0f, isMock = false)
        )
        assertFalse(eval.passed)
        assertEquals(GpsVerificationResult.REJECTED_OUTSIDE_GEOFENCE, eval.result)
        assertTrue((eval.distanceMeters ?: 0.0) > 50.0)
    }

    @Test
    fun inaccurateGpsReadingExceedingThresholdIsRejected() {
        val eval = GeofenceEngine.evaluateLocation(
            registeredLat = propLat,
            registeredLng = propLng,
            geofenceRadiusMeters = 50.0,
            maxAccuracyMeters = 20.0f,
            permissionGranted = true,
            reading = DeviceGpsReading(propLat, propLng, accuracyMeters = 36.0f, isMock = false)
        )
        assertFalse(eval.passed)
        assertEquals(GpsVerificationResult.REJECTED_POOR_ACCURACY, eval.result)
    }

    @Test
    fun mockGpsLocationIsRejected() {
        val eval = GeofenceEngine.evaluateLocation(
            registeredLat = propLat,
            registeredLng = propLng,
            geofenceRadiusMeters = 50.0,
            maxAccuracyMeters = 20.0f,
            permissionGranted = true,
            reading = DeviceGpsReading(propLat, propLng, accuracyMeters = 5.0f, isMock = true)
        )
        assertFalse(eval.passed)
        assertEquals(GpsVerificationResult.REJECTED_MOCK_GPS, eval.result)
    }

    @Test
    fun deniedLocationPermissionIsRejected() {
        val eval = GeofenceEngine.evaluateLocation(
            registeredLat = propLat,
            registeredLng = propLng,
            geofenceRadiusMeters = 50.0,
            maxAccuracyMeters = 20.0f,
            permissionGranted = false,
            reading = null
        )
        assertFalse(eval.passed)
        assertEquals(GpsVerificationResult.REJECTED_PERMISSION_DENIED, eval.result)
    }

    @Test
    fun reusedPhotoHashNonceIsRejected() {
        val eval = GeofenceEngine.evaluateLocation(
            registeredLat = propLat,
            registeredLng = propLng,
            geofenceRadiusMeters = 50.0,
            maxAccuracyMeters = 20.0f,
            permissionGranted = true,
            reading = DeviceGpsReading(propLat, propLng, accuracyMeters = 6.0f, isMock = false),
            captureNonceAlreadyUsed = true
        )
        assertFalse(eval.passed)
        assertEquals(GpsVerificationResult.REJECTED_REUSED_PHOTO, eval.result)
    }

    @Test
    fun suspiciousRapidLocationJumpIsBlocked() {
        val now = System.currentTimeMillis()
        val previousLog = GpsVerificationLogEntity(
            id = 1L,
            propertyId = 10L,
            userId = 3L,
            userName = "Owner",
            registeredLat = propLat,
            registeredLng = propLng,
            capturedLat = 12.880000, // ~10.2 km away
            capturedLng = 77.594600,
            distanceMeters = 10185.0,
            geofenceRadiusMeters = 50.0,
            accuracyMeters = 8.0f,
            accuracyThresholdMeters = 20.0f,
            isMockDetected = false,
            result = GpsVerificationResult.REJECTED_OUTSIDE_GEOFENCE.name,
            reason = "Far away",
            createdAt = now - 10_000L // 10 seconds ago
        )
        val eval = GeofenceEngine.evaluateLocation(
            registeredLat = propLat,
            registeredLng = propLng,
            geofenceRadiusMeters = 50.0,
            maxAccuracyMeters = 20.0f,
            permissionGranted = true,
            reading = DeviceGpsReading(propLat, propLng, accuracyMeters = 6.0f, isMock = false, capturedAtMillis = now),
            previousLogs = listOf(previousLog)
        )
        assertFalse(eval.passed)
        assertEquals(GpsVerificationResult.REJECTED_SUSPICIOUS_JUMP, eval.result)
    }

    @Test
    fun passwordHashingSaltingAndValidationWorkProperly() {
        val hash1 = SecurityUtils.hashPassword("Outbroker@2026")
        val hash2 = SecurityUtils.hashPassword("Outbroker@2026")
        assertTrue(hash1 != hash2) // Unique per-user salt
        assertTrue(SecurityUtils.verifyPassword("Outbroker@2026", hash1))
        assertFalse(SecurityUtils.verifyPassword("WrongPassword", hash1))
        assertTrue(SecurityUtils.isValidEmail("owner@outbroker.in"))
        assertFalse(SecurityUtils.isValidEmail("not-an-email"))
        assertTrue(SecurityUtils.isValidPhone("+91 9876543210"))
        assertFalse(SecurityUtils.isValidPhone("12345"))
    }

    @Test
    fun criticalPropertyEditsTriggerMandatoryReapproval() {
        val base = PropertyEntity(
            id = 1L,
            ownerId = 3L,
            title = "2BHK Indiranagar",
            description = "Nice flat",
            purpose = ListingPurpose.RENT.name,
            propertyType = "APARTMENT",
            priceAmount = 40000L,
            depositAmount = 120000L,
            bhk = 2,
            bathrooms = 2,
            areaSqft = 1200,
            furnishing = "SEMI_FURNISHED",
            availabilityDate = "Immediate",
            city = "Bengaluru",
            locality = "Indiranagar",
            address = "100 Feet Road",
            latitude = propLat,
            longitude = propLng
        )
        // Non-critical description edit should NOT require reapproval
        assertFalse(SecurityUtils.requiresReapprovalOnEdit(base, base.copy(description = "Updated description only")))
        // Critical price, locality, or BHK edit MUST trigger reapproval
        assertTrue(SecurityUtils.requiresReapprovalOnEdit(base, base.copy(priceAmount = 48000L)))
        assertTrue(SecurityUtils.requiresReapprovalOnEdit(base, base.copy(bhk = 3)))
        assertTrue(SecurityUtils.requiresReapprovalOnEdit(base, base.copy(locality = "Koramangala")))
    }

    @Test
    fun duplicateListingDetectionFlagsNearbySameBhkAndPurpose() {
        val target = PropertyEntity(
            id = 2L,
            ownerId = 3L,
            title = "2BHK Flat Near Metro",
            description = "Desc",
            purpose = ListingPurpose.RENT.name,
            propertyType = "APARTMENT",
            priceAmount = 40000L,
            depositAmount = 100000L,
            bhk = 2,
            bathrooms = 2,
            areaSqft = 1180,
            furnishing = "SEMI_FURNISHED",
            availabilityDate = "Immediate",
            city = "Bengaluru",
            locality = "Indiranagar",
            address = "100 Feet Road",
            latitude = 12.971650,
            longitude = 77.594600
        )
        val existing = target.copy(id = 1L, latitude = 12.971600)
        val matches = SecurityUtils.detectPotentialDuplicates(target, listOf(existing, target), radiusMeters = 250.0)
        assertEquals(1, matches.size)
        assertEquals(1L, matches.first().matchingPropertyId)
    }
}
