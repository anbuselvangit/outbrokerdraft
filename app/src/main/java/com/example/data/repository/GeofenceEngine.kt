package com.example.data.repository

import com.example.data.model.GpsVerificationLogEntity
import com.example.data.model.GpsVerificationResult
import java.util.Locale

data class DeviceGpsReading(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val isMock: Boolean,
    val capturedAtMillis: Long = System.currentTimeMillis()
)

data class GeofenceEvaluation(
    val passed: Boolean,
    val result: GpsVerificationResult,
    val distanceMeters: Double?,
    val message: String
)

/**
 * Deterministic GPS Geofencing & Anti-Spoofing Engine (Android & Spring Boot server-parity).
 * Accounts for real-world GPS accuracy tolerances (never claiming exact positioning).
 */
object GeofenceEngine {
    const val DEFAULT_GEOFENCE_RADIUS_METERS = 50.0
    const val DEFAULT_MAX_ACCURACY_METERS = 20.0f
    private const val MAX_REALISTIC_SPEED_MPS = 45.0 // ~162 km/h impossible jump detection across quick attempts

    fun evaluateLocation(
        registeredLat: Double,
        registeredLng: Double,
        geofenceRadiusMeters: Double,
        maxAccuracyMeters: Float,
        permissionGranted: Boolean,
        reading: DeviceGpsReading?,
        previousLogs: List<GpsVerificationLogEntity> = emptyList(),
        captureNonceAlreadyUsed: Boolean = false
    ): GeofenceEvaluation {
        if (!permissionGranted) {
            return GeofenceEvaluation(
                passed = false,
                result = GpsVerificationResult.REJECTED_PERMISSION_DENIED,
                distanceMeters = null,
                message = "Location permission is required. Photo verification rejected because GPS access was denied."
            )
        }

        if (reading == null) {
            return GeofenceEvaluation(
                passed = false,
                result = GpsVerificationResult.REJECTED_POOR_ACCURACY,
                distanceMeters = null,
                message = "Unable to obtain a live GPS fix from the device. Move outdoors near the property and retry."
            )
        }

        if (reading.isMock) {
            return GeofenceEvaluation(
                passed = false,
                result = GpsVerificationResult.REJECTED_MOCK_GPS,
                distanceMeters = null,
                message = "Mock or spoofed GPS location detected. Disable mock location apps and retry at the property."
            )
        }

        if (captureNonceAlreadyUsed) {
            return GeofenceEvaluation(
                passed = false,
                result = GpsVerificationResult.REJECTED_REUSED_PHOTO,
                distanceMeters = null,
                message = "Duplicate or previously uploaded photo detected. Capture a fresh live photo using the in-app camera."
            )
        }

        val distanceMeters = SecurityUtils.distanceKm(
            registeredLat, registeredLng,
            reading.latitude, reading.longitude
        ) * 1000.0

        // Check suspicious impossible travel jump against the most recent logged attempt
        val lastLog = previousLogs.firstOrNull { it.capturedLat != null && it.capturedLng != null }
        if (lastLog != null && lastLog.capturedLat != null && lastLog.capturedLng != null) {
            val deltaSeconds = ((reading.capturedAtMillis - lastLog.createdAt) / 1000.0).coerceAtLeast(1.0)
            if (deltaSeconds <= 600.0) {
                val jumpMeters = SecurityUtils.distanceKm(
                    lastLog.capturedLat, lastLog.capturedLng,
                    reading.latitude, reading.longitude
                ) * 1000.0
                val impliedSpeedMps = jumpMeters / deltaSeconds
                if (jumpMeters > 2000.0 && impliedSpeedMps > MAX_REALISTIC_SPEED_MPS) {
                    return GeofenceEvaluation(
                        passed = false,
                        result = GpsVerificationResult.REJECTED_SUSPICIOUS_JUMP,
                        distanceMeters = distanceMeters,
                        message = String.format(
                            Locale.US,
                            "Suspicious GPS jump detected (%.0fm in %.0fs). Location verification blocked for security audit.",
                            jumpMeters, deltaSeconds
                        )
                    )
                }
            }
        }

        if (reading.accuracyMeters <= 0f || reading.accuracyMeters > maxAccuracyMeters) {
            return GeofenceEvaluation(
                passed = false,
                result = GpsVerificationResult.REJECTED_POOR_ACCURACY,
                distanceMeters = distanceMeters,
                message = String.format(
                    Locale.US,
                    "GPS accuracy (±%.1fm) exceeds the maximum allowed threshold (±%.0fm). Wait for a stronger satellite lock.",
                    reading.accuracyMeters, maxAccuracyMeters
                )
            )
        }

        if (distanceMeters > geofenceRadiusMeters) {
            return GeofenceEvaluation(
                passed = false,
                result = GpsVerificationResult.REJECTED_OUTSIDE_GEOFENCE,
                distanceMeters = distanceMeters,
                message = String.format(
                    Locale.US,
                    "Outside property geofence: you are %.1fm away (permitted radius: %.0fm). Move onto the property premises.",
                    distanceMeters, geofenceRadiusMeters
                )
            )
        }

        return GeofenceEvaluation(
            passed = true,
            result = GpsVerificationResult.VERIFIED,
            distanceMeters = distanceMeters,
            message = String.format(
                Locale.US,
                "Location verified: %.1fm from property (geofence %.0fm, GPS accuracy ±%.1fm).",
                distanceMeters, geofenceRadiusMeters, reading.accuracyMeters
            )
        )
    }
}
