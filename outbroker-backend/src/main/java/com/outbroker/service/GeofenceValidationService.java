package com.outbroker.service;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/**
 * Authoritative Server-Side GPS Geofencing & Anti-Spoofing Verification Engine.
 *
 * Security invariants:
 *  - Recomputes Haversine distance strictly from DB property coordinates.
 *  - Applies validated radius (default 50m, clamped 15m..500m) and accuracy threshold (default 20m, clamped 5m..100m)
 *    sourced from system_settings.
 *  - Rejects mock GPS, replayed nonces, duplicate photo hashes, stale GPS fixes (> maxFixAgeSeconds behind server receipt),
 *    poor GPS accuracy, suspicious jump velocity from previous persisted attempts, and coordinates outside the geofence.
 *  - Uses honest messaging acknowledging that consumer GPS readings are approximate rather than exact.
 */
@Service
public class GeofenceValidationService {

    public static final double DEFAULT_GEOFENCE_RADIUS_METERS = 50.0;
    public static final double MIN_GEOFENCE_RADIUS_METERS = 15.0;
    public static final double MAX_GEOFENCE_RADIUS_METERS = 500.0;

    public static final double DEFAULT_MAX_ACCURACY_METERS = 20.0;
    public static final double MIN_ACCURACY_THRESHOLD_METERS = 5.0;
    public static final double MAX_ACCURACY_THRESHOLD_METERS = 100.0;

    public static final long DEFAULT_MAX_FIX_AGE_SECONDS = 120L;
    private static final long MAX_FUTURE_CLOCK_SKEW_SECONDS = 30L;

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
            boolean photoHashAlreadyUsed,
            Instant capturedAt,
            Instant serverReceivedAt,
            Long maxFixAgeSeconds,
            Double previousAttemptLat,
            Double previousAttemptLng,
            Long secondsSincePreviousAttempt
    ) {
        /** Convenience constructor for unit tests without explicit timestamps (uses fresh current instant). */
        public GpsValidationRequest(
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
        ) {
            this(
                    registeredLat, registeredLng, geofenceRadiusMeters, maxAccuracyMeters,
                    capturedLat, capturedLng, accuracyMeters, isMockLocation,
                    captureNonceAlreadyUsed, false, Instant.now(), Instant.now(),
                    DEFAULT_MAX_FIX_AGE_SECONDS, previousAttemptLat, previousAttemptLng,
                    secondsSincePreviousAttempt
            );
        }
    }

    public record GpsValidationResult(
            boolean passed,
            String resultCode,
            Double distanceMeters,
            double effectiveRadiusMeters,
            double effectiveMaxAccuracyMeters,
            String message
    ) {}

    public double sanitizeRadius(Double configuredRadius) {
        if (configuredRadius == null || Double.isNaN(configuredRadius) || Double.isInfinite(configuredRadius)) {
            return DEFAULT_GEOFENCE_RADIUS_METERS;
        }
        if (configuredRadius < MIN_GEOFENCE_RADIUS_METERS || configuredRadius > MAX_GEOFENCE_RADIUS_METERS) {
            return Math.max(MIN_GEOFENCE_RADIUS_METERS, Math.min(MAX_GEOFENCE_RADIUS_METERS, configuredRadius));
        }
        return configuredRadius;
    }

    public double sanitizeAccuracyThreshold(Double configuredAccuracy) {
        if (configuredAccuracy == null || Double.isNaN(configuredAccuracy) || Double.isInfinite(configuredAccuracy)) {
            return DEFAULT_MAX_ACCURACY_METERS;
        }
        return Math.max(MIN_ACCURACY_THRESHOLD_METERS, Math.min(MAX_ACCURACY_THRESHOLD_METERS, configuredAccuracy));
    }

    public GpsValidationResult validate(GpsValidationRequest req) {
        double radius = sanitizeRadius(req.geofenceRadiusMeters());
        double maxAcc = sanitizeAccuracyThreshold(req.maxAccuracyMeters());
        long maxAgeSec = req.maxFixAgeSeconds() != null && req.maxFixAgeSeconds() > 0
                ? req.maxFixAgeSeconds()
                : DEFAULT_MAX_FIX_AGE_SECONDS;
        Instant receivedAt = req.serverReceivedAt() != null ? req.serverReceivedAt() : Instant.now();

        if (req.capturedLat() == null || req.capturedLng() == null
                || !Double.isFinite(req.capturedLat()) || !Double.isFinite(req.capturedLng())
                || req.capturedLat() < -90.0 || req.capturedLat() > 90.0
                || req.capturedLng() < -180.0 || req.capturedLng() > 180.0) {
            return new GpsValidationResult(false, "REJECTED_PERMISSION_DENIED", null, radius, maxAcc,
                    "A valid live GPS fix is required for property photo verification.");
        }

        double distanceMeters = haversineMeters(
                req.registeredLat(), req.registeredLng(),
                req.capturedLat(), req.capturedLng()
        );

        if (req.isMockLocation()) {
            return new GpsValidationResult(false, "REJECTED_MOCK_GPS", distanceMeters, radius, maxAcc,
                    "Mock or simulated GPS provider detected. Please disable mock location apps and capture a live photo on-site.");
        }

        if (req.captureNonceAlreadyUsed()) {
            return new GpsValidationResult(false, "REJECTED_INVALID_NONCE", distanceMeters, radius, maxAcc,
                    "Verification challenge nonce is invalid, expired, or already used. Request a fresh challenge and recapture.");
        }

        if (req.photoHashAlreadyUsed()) {
            return new GpsValidationResult(false, "REJECTED_REUSED_PHOTO", distanceMeters, radius, maxAcc,
                    "This photograph matches a previously submitted image hash. Capture a brand-new live photo on-site.");
        }

        if (req.capturedAt() == null) {
            return new GpsValidationResult(false, "REJECTED_STALE_FIX", distanceMeters, radius, maxAcc,
                    "Hardware GPS fix timestamp is missing. Please acquire a fresh GPS reading before capturing.");
        }

        long fixAgeSeconds = Duration.between(req.capturedAt(), receivedAt).getSeconds();
        if (fixAgeSeconds > maxAgeSec) {
            return new GpsValidationResult(false, "REJECTED_STALE_FIX", distanceMeters, radius, maxAcc,
                    String.format(Locale.US,
                            "GPS fix is stale (%ds older than server receipt time; maximum allowed is %ds). Move to an open area for a fresh fix.",
                            fixAgeSeconds, maxAgeSec));
        }
        if (fixAgeSeconds < -MAX_FUTURE_CLOCK_SKEW_SECONDS) {
            return new GpsValidationResult(false, "REJECTED_STALE_FIX", distanceMeters, radius, maxAcc,
                    "GPS fix timestamp is too far ahead of server time. Check device clock synchronization and retry.");
        }

        if (req.previousAttemptLat() != null && req.previousAttemptLng() != null
                && req.secondsSincePreviousAttempt() != null && req.secondsSincePreviousAttempt() <= 600L) {
            double deltaSec = Math.max(1.0, req.secondsSincePreviousAttempt().doubleValue());
            double jumpMeters = haversineMeters(
                    req.previousAttemptLat(), req.previousAttemptLng(),
                    req.capturedLat(), req.capturedLng()
            );
            if (jumpMeters > 2000.0 && (jumpMeters / deltaSec) > MAX_REALISTIC_SPEED_MPS) {
                return new GpsValidationResult(false, "REJECTED_SUSPICIOUS_JUMP", distanceMeters, radius, maxAcc,
                        String.format(Locale.US,
                                "Suspicious location jump detected (%.0fm in %.0fs since prior attempt). Verification rejected.",
                                jumpMeters, deltaSec));
            }
        }

        if (req.accuracyMeters() == null || !Double.isFinite(req.accuracyMeters())
                || req.accuracyMeters() <= 0.0 || req.accuracyMeters() > maxAcc) {
            return new GpsValidationResult(false, "REJECTED_POOR_ACCURACY", distanceMeters, radius, maxAcc,
                    String.format(Locale.US,
                            "GPS accuracy (±%.1fm) exceeds the allowed threshold (±%.0fm). Consumer GPS is approximate; step outdoors for a stronger satellite lock.",
                            req.accuracyMeters() == null ? 0.0 : req.accuracyMeters(), maxAcc));
        }

        if (distanceMeters > radius) {
            return new GpsValidationResult(false, "REJECTED_OUTSIDE_GEOFENCE", distanceMeters, radius, maxAcc,
                    String.format(Locale.US,
                            "Approximate GPS reading is %.1fm from the registered property pin (allowed radius: %.0fm). Move closer to the property and retry.",
                            distanceMeters, radius));
        }

        return new GpsValidationResult(true, "PENDING_ADMIN_REVIEW", distanceMeters, radius, maxAcc,
                String.format(Locale.US,
                        "Approximate GPS reading (±%.1fm accuracy) is %.1fm from the registered pin (within %.0fm radius). Submitted for Administrator review.",
                        req.accuracyMeters(), distanceMeters, radius));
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
