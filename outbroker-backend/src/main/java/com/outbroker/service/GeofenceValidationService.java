package com.outbroker.service;

import org.springframework.stereotype.Service;

import java.util.Locale;

/**
 * Server-side GPS Geofencing & Anti-Spoofing Verification Engine.
 * Mirrors Android GeofenceEngine and acts as the authoritative backend gate before accepting
 * verified property photos or persisting verified coordinates to PostgreSQL/PostGIS.
 */
@Service
public class GeofenceValidationService {

    public static final double DEFAULT_GEOFENCE_RADIUS_METERS = 50.0;
    public static final double DEFAULT_MAX_ACCURACY_METERS = 20.0;
    private static final double EARTH_RADIUS_METERS = 6_371_000.0;
    private static final double MAX_REALISTIC_SPEED_MPS = 45.0;

    public record GpsValidationRequest(
            double registeredLat,
            double registeredLng,
            Double geofenceRadiusMeters,
            Double maxAccuracyMeters,
            Double capturedLat,
            Double capturedLng,
            Double accuracyMeters,
            boolean isMockLocation,
            boolean captureNonceAlreadyUsed,
            Double previousAttemptLat,
            Double previousAttemptLng,
            Long secondsSincePreviousAttempt
    ) {}

    public record GpsValidationResult(
            boolean passed,
            String resultCode,
            Double distanceMeters,
            String message
    ) {}

    public GpsValidationResult validate(GpsValidationRequest req) {
        double radius = req.geofenceRadiusMeters() != null && req.geofenceRadiusMeters() >= 15.0
                ? Math.min(req.geofenceRadiusMeters(), 500.0)
                : DEFAULT_GEOFENCE_RADIUS_METERS;
        double maxAcc = req.maxAccuracyMeters() != null && req.maxAccuracyMeters() > 0.0
                ? req.maxAccuracyMeters()
                : DEFAULT_MAX_ACCURACY_METERS;

        if (req.capturedLat() == null || req.capturedLng() == null) {
            return new GpsValidationResult(false, "REJECTED_PERMISSION_DENIED", null,
                    "Live GPS coordinates are required for property photo verification.");
        }
        if (req.isMockLocation()) {
            return new GpsValidationResult(false, "REJECTED_MOCK_GPS", null,
                    "Mock or spoofed GPS detected. Photo verification rejected.");
        }
        if (req.captureNonceAlreadyUsed()) {
            return new GpsValidationResult(false, "REJECTED_REUSED_PHOTO", null,
                    "Duplicate capture nonce/hash detected. Capture a fresh live photo.");
        }

        double distanceMeters = haversineMeters(
                req.registeredLat(), req.registeredLng(),
                req.capturedLat(), req.capturedLng()
        );

        if (req.previousAttemptLat() != null && req.previousAttemptLng() != null
                && req.secondsSincePreviousAttempt() != null && req.secondsSincePreviousAttempt() <= 600L) {
            double deltaSec = Math.max(1.0, req.secondsSincePreviousAttempt().doubleValue());
            double jumpMeters = haversineMeters(
                    req.previousAttemptLat(), req.previousAttemptLng(),
                    req.capturedLat(), req.capturedLng()
            );
            if (jumpMeters > 2000.0 && (jumpMeters / deltaSec) > MAX_REALISTIC_SPEED_MPS) {
                return new GpsValidationResult(false, "REJECTED_SUSPICIOUS_JUMP", distanceMeters,
                        String.format(Locale.US, "Suspicious GPS jump detected (%.0fm in %.0fs).", jumpMeters, deltaSec));
            }
        }

        if (req.accuracyMeters() == null || req.accuracyMeters() <= 0.0 || req.accuracyMeters() > maxAcc) {
            return new GpsValidationResult(false, "REJECTED_POOR_ACCURACY", distanceMeters,
                    String.format(Locale.US, "GPS accuracy (±%.1fm) exceeds allowed threshold (±%.0fm).",
                            req.accuracyMeters() == null ? 0.0 : req.accuracyMeters(), maxAcc));
        }

        if (distanceMeters > radius) {
            return new GpsValidationResult(false, "REJECTED_OUTSIDE_GEOFENCE", distanceMeters,
                    String.format(Locale.US, "Outside property geofence: %.1fm away (allowed: %.0fm).",
                            distanceMeters, radius));
        }

        return new GpsValidationResult(true, "VERIFIED", distanceMeters,
                String.format(Locale.US, "Verified inside property geofence: %.1fm from property (±%.1fm accuracy).",
                        distanceMeters, req.accuracyMeters()));
    }

    public double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }
}
