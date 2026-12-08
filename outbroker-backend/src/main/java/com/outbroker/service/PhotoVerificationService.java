package com.outbroker.service;

import com.outbroker.common.ApiExceptions;
import com.outbroker.dto.VerificationDtos;
import com.outbroker.entity.AdminActivityLog;
import com.outbroker.entity.GpsVerificationLog;
import com.outbroker.entity.Notification;
import com.outbroker.entity.Property;
import com.outbroker.entity.PropertyImage;
import com.outbroker.entity.SystemSetting;
import com.outbroker.entity.User;
import com.outbroker.entity.VerificationAuditHistory;
import com.outbroker.entity.VerificationChallenge;
import com.outbroker.entity.VerificationSubmission;
import com.outbroker.repository.AdminActivityLogRepository;
import com.outbroker.repository.GpsVerificationLogRepository;
import com.outbroker.repository.NotificationRepository;
import com.outbroker.repository.PropertyImageRepository;
import com.outbroker.repository.PropertyRepository;
import com.outbroker.repository.SystemSettingRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.repository.VerificationAuditHistoryRepository;
import com.outbroker.repository.VerificationChallengeRepository;
import com.outbroker.repository.VerificationSubmissionRepository;
import com.outbroker.storage.PrivatePhotoStorageService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Authoritative server-side Live Photo & GPS Verification workflow service.
 *
 * Security guarantees:
 *  - User identity comes strictly from the authenticated JWT principal.
 *  - Single-use 10-minute challenge nonces are rate-limited per (user, property) and per user.
 *  - Every upload validates JPEG magic bytes, file size, global SHA-256 uniqueness, fresh GPS fix,
 *    mock GPS flag, suspicious jumps from prior persisted attempts, and system_settings radius/accuracy.
 *  - Every attempt (pass or fail) is recorded in append-only gps_verification_logs.
 *  - Private photos are stored via PrivatePhotoStorageService (S3/R2 in prod, zero public URLs).
 *  - location_verified becomes true ONLY when the single designated ADMIN approves a submission.
 */
@Service
public class PhotoVerificationService {

    public static final String SETTING_RADIUS_KEY = "default_geofence_radius_meters";
    public static final String SETTING_ACCURACY_KEY = "max_gps_accuracy_threshold_meters";

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final PropertyRepository propertyRepository;
    private final UserRepository userRepository;
    private final SystemSettingRepository systemSettingRepository;
    private final VerificationChallengeRepository challengeRepository;
    private final VerificationSubmissionRepository submissionRepository;
    private final VerificationAuditHistoryRepository auditHistoryRepository;
    private final GpsVerificationLogRepository gpsLogRepository;
    private final PropertyImageRepository propertyImageRepository;
    private final NotificationRepository notificationRepository;
    private final AdminActivityLogRepository adminActivityLogRepository;
    private final GeofenceValidationService geofenceValidationService;
    private final PrivatePhotoStorageService storageService;

    private final long maxPhotoBytes;
    private final long challengeTtlSeconds;
    private final long maxFixAgeSeconds;
    private final int challengeLimitPerProperty;
    private final int challengeLimitPerUser;
    private final long challengeRateWindowSeconds;

    public PhotoVerificationService(
            PropertyRepository propertyRepository,
            UserRepository userRepository,
            SystemSettingRepository systemSettingRepository,
            VerificationChallengeRepository challengeRepository,
            VerificationSubmissionRepository submissionRepository,
            VerificationAuditHistoryRepository auditHistoryRepository,
            GpsVerificationLogRepository gpsLogRepository,
            PropertyImageRepository propertyImageRepository,
            NotificationRepository notificationRepository,
            AdminActivityLogRepository adminActivityLogRepository,
            GeofenceValidationService geofenceValidationService,
            PrivatePhotoStorageService storageService,
            @Value("${outbroker.verification.max-photo-bytes:8388608}") long maxPhotoBytes,
            @Value("${outbroker.verification.challenge-ttl-seconds:600}") long challengeTtlSeconds,
            @Value("${outbroker.verification.max-fix-age-seconds:120}") long maxFixAgeSeconds,
            @Value("${outbroker.verification.challenge-rate-limit-per-property:5}") int challengeLimitPerProperty,
            @Value("${outbroker.verification.challenge-rate-limit-per-user:15}") int challengeLimitPerUser,
            @Value("${outbroker.verification.challenge-rate-window-seconds:600}") long challengeRateWindowSeconds
    ) {
        this.propertyRepository = propertyRepository;
        this.userRepository = userRepository;
        this.systemSettingRepository = systemSettingRepository;
        this.challengeRepository = challengeRepository;
        this.submissionRepository = submissionRepository;
        this.auditHistoryRepository = auditHistoryRepository;
        this.gpsLogRepository = gpsLogRepository;
        this.propertyImageRepository = propertyImageRepository;
        this.notificationRepository = notificationRepository;
        this.adminActivityLogRepository = adminActivityLogRepository;
        this.geofenceValidationService = geofenceValidationService;
        this.storageService = storageService;
        this.maxPhotoBytes = maxPhotoBytes;
        this.challengeTtlSeconds = challengeTtlSeconds;
        this.maxFixAgeSeconds = maxFixAgeSeconds;
        this.challengeLimitPerProperty = challengeLimitPerProperty;
        this.challengeLimitPerUser = challengeLimitPerUser;
        this.challengeRateWindowSeconds = challengeRateWindowSeconds;
    }

    @Transactional
    public VerificationDtos.ChallengeResponse issueChallenge(Long userId, Long propertyId) {
        User owner = requireActiveUser(userId);
        Property property = requireProperty(propertyId);
        if (!property.getOwnerId().equals(owner.getId())) {
            throw new ApiExceptions.ForbiddenOperationException("Only the property owner can request a verification challenge.");
        }
        if ("DELETED".equalsIgnoreCase(property.getStatus())) {
            throw new ApiExceptions.ConflictException("Deleted properties cannot be verified.");
        }

        Instant now = Instant.now();
        Instant windowStart = now.minusSeconds(challengeRateWindowSeconds);

        long propertyCount = challengeRepository.countByUserIdAndPropertyIdAndCreatedAtAfter(
                owner.getId(), property.getId(), windowStart
        );
        if (propertyCount >= challengeLimitPerProperty) {
            throw new ApiExceptions.TooManyRequestsException(
                    "Too many verification challenge requests for this property. Please wait before requesting another challenge.",
                    challengeRateWindowSeconds
            );
        }

        long userCount = challengeRepository.countByUserIdAndCreatedAtAfter(owner.getId(), windowStart);
        if (userCount >= challengeLimitPerUser) {
            throw new ApiExceptions.TooManyRequestsException(
                    "Too many verification challenge requests for your account. Please wait before retrying.",
                    challengeRateWindowSeconds
            );
        }

        // Anti-hoarding: invalidate any prior unused challenge for this (user, property)
        challengeRepository.invalidateOpenChallengesForProperty(owner.getId(), property.getId(), now);

        byte[] randomBytes = new byte[32];
        SECURE_RANDOM.nextBytes(randomBytes);
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        Instant expiresAt = now.plusSeconds(challengeTtlSeconds);

        VerificationChallenge challenge = new VerificationChallenge();
        challenge.setPropertyId(property.getId());
        challenge.setUserId(owner.getId());
        challenge.setNonce(nonce);
        challenge.setExpiresAt(expiresAt);
        challengeRepository.save(challenge);

        double radius = resolveConfiguredRadius(property);
        double maxAccuracy = resolveConfiguredAccuracy();

        return new VerificationDtos.ChallengeResponse(
                nonce,
                expiresAt,
                radius,
                maxAccuracy,
                maxPhotoBytes,
                String.format(Locale.US,
                        "Capture a live in-app photo near the property. GPS readings are approximate; capture within %.0fm and ±%.0fm accuracy before the 10-minute challenge expires.",
                        radius, maxAccuracy)
        );
    }

    @Transactional
    public VerificationDtos.VerificationUploadResult submitLivePhotoVerification(
            Long userId,
            Long propertyId,
            MultipartFile photoFile,
            Double capturedLat,
            Double capturedLng,
            Double accuracyMeters,
            Long capturedAtEpochMillis,
            boolean isMockLocation,
            String nonce
    ) {
        if (capturedLat != null && (!Double.isFinite(capturedLat) || capturedLat < -90.0 || capturedLat > 90.0)) {
            throw new ApiExceptions.BadRequestException("Latitude must be a finite number between -90 and 90.");
        }
        if (capturedLng != null && (!Double.isFinite(capturedLng) || capturedLng < -180.0 || capturedLng > 180.0)) {
            throw new ApiExceptions.BadRequestException("Longitude must be a finite number between -180 and 180.");
        }

        User owner = requireActiveUser(userId);
        Property property = requireProperty(propertyId);
        if (!property.getOwnerId().equals(owner.getId())) {
            throw new ApiExceptions.ForbiddenOperationException("Only the property owner can submit live photo verification.");
        }
        if ("DELETED".equalsIgnoreCase(property.getStatus())) {
            throw new ApiExceptions.ConflictException("Deleted properties cannot be verified.");
        }

        Instant receivedAt = Instant.now();
        double radius = resolveConfiguredRadius(property);
        double maxAccuracy = resolveConfiguredAccuracy();

        // 1. Validate single-use challenge nonce bound to (userId, propertyId)
        String cleanNonce = nonce != null ? nonce.trim() : "";
        Optional<VerificationChallenge> optChallenge = cleanNonce.isEmpty()
                ? Optional.empty()
                : challengeRepository.findByNonce(cleanNonce);

        boolean nonceInvalidOrUsed = optChallenge.isEmpty()
                || !optChallenge.get().getUserId().equals(owner.getId())
                || !optChallenge.get().getPropertyId().equals(property.getId())
                || optChallenge.get().getUsedAt() != null
                || optChallenge.get().getInvalidatedAt() != null
                || !optChallenge.get().getExpiresAt().isAfter(receivedAt)
                || submissionRepository.existsByNonce(cleanNonce);

        // Consume valid nonce immediately so it can never be replayed even if upload later fails
        if (!nonceInvalidOrUsed) {
            VerificationChallenge challenge = optChallenge.get();
            challenge.setUsedAt(receivedAt);
            challengeRepository.saveAndFlush(challenge);
        }

        // 2. Read & validate JPEG bytes (max size -> 413 REJECTED_PHOTO_TOO_LARGE; magic bytes FF D8 FF -> 415 REJECTED_INVALID_IMAGE)
        byte[] jpegBytes = null;
        String sha256 = null;
        String fileError = null;
        String fileErrorCode = "REJECTED_INVALID_IMAGE";

        if (photoFile == null || photoFile.isEmpty()) {
            fileError = "A live JPEG photograph is required.";
            fileErrorCode = "REJECTED_INVALID_IMAGE";
        } else if (photoFile.getSize() > maxPhotoBytes) {
            fileError = String.format(Locale.US, "Photo exceeds maximum allowed size (%.1f MB).", maxPhotoBytes / (1024.0 * 1024.0));
            fileErrorCode = "REJECTED_PHOTO_TOO_LARGE";
        } else {
            try {
                jpegBytes = photoFile.getBytes();
                if (jpegBytes.length > maxPhotoBytes) {
                    fileError = String.format(Locale.US, "Photo exceeds maximum allowed size (%.1f MB).", maxPhotoBytes / (1024.0 * 1024.0));
                    fileErrorCode = "REJECTED_PHOTO_TOO_LARGE";
                } else if (!hasValidJpegMagicBytes(jpegBytes)) {
                    fileError = "Uploaded file is not a valid JPEG image (invalid magic bytes).";
                    fileErrorCode = "REJECTED_INVALID_IMAGE";
                } else {
                    sha256 = computeSha256Hex(jpegBytes);
                }
            } catch (IOException e) {
                fileError = "Unable to read uploaded photograph bytes.";
                fileErrorCode = "REJECTED_INVALID_IMAGE";
            }
        }

        if (fileError != null) {
            Double dist = (capturedLat != null && capturedLng != null)
                    ? geofenceValidationService.haversineMeters(property.getLatitude(), property.getLongitude(), capturedLat, capturedLng)
                    : null;
            saveGpsAttemptLog(property, owner.getId(), capturedLat, capturedLng, dist, radius,
                    accuracyMeters, maxAccuracy, isMockLocation, fileErrorCode, fileError);
            return new VerificationDtos.VerificationUploadResult(
                    false, null, "REJECTED", fileErrorCode,
                    dist, accuracyMeters != null ? accuracyMeters.floatValue() : null,
                    radius, maxAccuracy, fileError
            );
        }

        boolean duplicateHash = submissionRepository.existsBySha256(sha256);

        // 3. Look up previous persisted attempt for server-side jump detection
        Optional<GpsVerificationLog> prevAttempt =
                gpsLogRepository.findTopByUserIdAndCapturedLatIsNotNullAndCapturedLngIsNotNullOrderByCreatedAtDesc(owner.getId());
        Double prevLat = prevAttempt.map(GpsVerificationLog::getCapturedLat).orElse(null);
        Double prevLng = prevAttempt.map(GpsVerificationLog::getCapturedLng).orElse(null);
        Long secondsSincePrev = prevAttempt
                .map(log -> Math.max(0L, Duration.between(log.getCreatedAt(), receivedAt).getSeconds()))
                .orElse(null);

        Instant capturedAt = capturedAtEpochMillis != null && capturedAtEpochMillis > 0
                ? Instant.ofEpochMilli(capturedAtEpochMillis)
                : null;

        // 4. Authoritative server-side geofence & anti-spoofing validation
        GeofenceValidationService.GpsValidationResult validation = geofenceValidationService.validate(
                new GeofenceValidationService.GpsValidationRequest(
                        property.getLatitude(),
                        property.getLongitude(),
                        radius,
                        maxAccuracy,
                        capturedLat,
                        capturedLng,
                        accuracyMeters,
                        isMockLocation,
                        nonceInvalidOrUsed,
                        duplicateHash,
                        capturedAt,
                        receivedAt,
                        maxFixAgeSeconds,
                        prevLat,
                        prevLng,
                        secondsSincePrev
                )
        );

        // 5. ALWAYS persist append-only gps_verification_logs entry (pass or fail)
        saveGpsAttemptLog(
                property, owner.getId(), capturedLat, capturedLng, validation.distanceMeters(),
                validation.effectiveRadiusMeters(), accuracyMeters, validation.effectiveMaxAccuracyMeters(),
                isMockLocation, validation.resultCode(), validation.message()
        );

        if (!validation.passed()) {
            return new VerificationDtos.VerificationUploadResult(
                    false, null, "REJECTED", validation.resultCode(),
                    validation.distanceMeters(),
                    accuracyMeters != null ? accuracyMeters.floatValue() : null,
                    validation.effectiveRadiusMeters(),
                    validation.effectiveMaxAccuracyMeters(),
                    validation.message()
            );
        }

        // 6. Store private photo in S3/R2 (or non-prod local fallback) — NEVER public URLs
        String storageKey = "verifications/property_" + property.getId() + "/" + UUID.randomUUID() + ".jpg";
        storageService.storePrivateJpeg(storageKey, jpegBytes);

        // 7. Create VerificationSubmission with PENDING_ADMIN_REVIEW (location_verified stays FALSE until Admin approval)
        VerificationSubmission submission = new VerificationSubmission();
        submission.setPropertyId(property.getId());
        submission.setUserId(owner.getId());
        submission.setStorageKey(storageKey);
        submission.setSha256(sha256);
        submission.setLat(capturedLat);
        submission.setLng(capturedLng);
        submission.setAccuracy(accuracyMeters.floatValue());
        submission.setDistance(validation.distanceMeters());
        submission.setCapturedAt(capturedAt);
        submission.setReceivedAt(receivedAt);
        submission.setNonce(cleanNonce);
        submission.setStatus(VerificationSubmission.STATUS_PENDING);
        VerificationSubmission savedSubmission = submissionRepository.saveAndFlush(submission);

        // 8. Persist full GPS metadata on PropertyImage (referencing private key only, UNVERIFIED until Admin approval)
        PropertyImage image = new PropertyImage();
        image.setPropertyId(property.getId());
        image.setUploaderId(owner.getId());
        image.setImageUrl("private://" + storageKey);
        image.setCover(propertyImageRepository.findByPropertyIdOrderBySortOrderAscIdAsc(property.getId()).isEmpty());
        image.setSortOrder(propertyImageRepository.findByPropertyIdOrderBySortOrderAscIdAsc(property.getId()).size());
        image.setCapturedLat(capturedLat);
        image.setCapturedLng(capturedLng);
        image.setGpsAccuracyMeters(accuracyMeters.floatValue());
        image.setDistanceMeters(validation.distanceMeters());
        image.setMockLocation(isMockLocation);
        image.setCaptureNonce(cleanNonce);
        image.setCapturedAt(capturedAt);
        image.setVerificationStatus("UNVERIFIED");
        propertyImageRepository.save(image);

        // 9. Append-only audit entry + notify single designated ADMIN
        recordAudit(
                savedSubmission.getId(), property.getId(), owner.getId(), owner.getRole(),
                "SUBMISSION_CREATED",
                String.format(Locale.US,
                        "Live verification photo uploaded (%s, sha256=%s, distance=%.1fm, accuracy=±%.1fm). Status: PENDING_ADMIN_REVIEW.",
                        storageService.storageBackendName(), sha256.substring(0, 12), validation.distanceMeters(), accuracyMeters)
        );
        notifySingleAdmin(
                property.getId(),
                "New Live Verification Photo Pending Review",
                String.format(Locale.US,
                        "%s submitted a live verification capture for \"%s\" (%.1fm from registered pin, ±%.1fm GPS accuracy).",
                        owner.getFullName(), property.getTitle(), validation.distanceMeters(), accuracyMeters)
        );

        return new VerificationDtos.VerificationUploadResult(
                true,
                savedSubmission.getId(),
                savedSubmission.getStatus(),
                validation.resultCode(),
                savedSubmission.getDistance(),
                savedSubmission.getAccuracy(),
                validation.effectiveRadiusMeters(),
                validation.effectiveMaxAccuracyMeters(),
                validation.message()
        );
    }

    @Transactional(readOnly = true)
    public VerificationDtos.OwnerVerificationStatusDto getOwnerVerificationStatus(Long userId, Long propertyId) {
        User owner = requireActiveUser(userId);
        Property property = requireProperty(propertyId);
        if (!property.getOwnerId().equals(owner.getId())) {
            throw new ApiExceptions.ForbiddenOperationException("You can only view verification status for your own properties.");
        }

        double radius = resolveConfiguredRadius(property);
        double maxAccuracy = resolveConfiguredAccuracy();
        Optional<VerificationSubmission> latest = submissionRepository.findTopByPropertyIdOrderByCreatedAtDesc(property.getId());

        return new VerificationDtos.OwnerVerificationStatusDto(
                property.getId(),
                property.isLocationVerified(),
                property.isLegacyPreV5Verified(),
                latest.map(VerificationSubmission::getId).orElse(null),
                latest.map(VerificationSubmission::getStatus).orElse(property.isLocationVerified() ? "APPROVED" : "NOT_SUBMITTED"),
                latest.map(VerificationSubmission::getDistance).orElse(null),
                latest.map(VerificationSubmission::getAccuracy).orElse(null),
                radius,
                maxAccuracy,
                latest.map(VerificationSubmission::getCapturedAt).orElse(null),
                latest.map(VerificationSubmission::getReceivedAt).orElse(null),
                latest.map(VerificationSubmission::getReviewedAt).orElse(null),
                latest.map(VerificationSubmission::getRejectionReason).orElse(null)
        );
    }

    @PreAuthorize("@perm.can(authentication, 'VERIFICATION_REVIEW', 'READ')")
    @Transactional(readOnly = true)
    public List<VerificationDtos.AdminVerificationSubmissionDto> listSubmissionsForAdmin(String statusFilter) {
        List<VerificationSubmission> submissions;
        if (statusFilter != null && !statusFilter.isBlank() && !"ALL".equalsIgnoreCase(statusFilter)) {
            submissions = submissionRepository.findByStatusOrderByCreatedAtAsc(statusFilter.trim().toUpperCase(Locale.ROOT));
        } else {
            submissions = submissionRepository.findAllByOrderByCreatedAtDesc();
        }
        return submissions.stream().map(this::toAdminDto).toList();
    }

    @PreAuthorize("@perm.can(authentication, 'VERIFICATION_REVIEW', 'READ')")
    @Transactional(readOnly = true)
    public VerificationDtos.AdminVerificationSubmissionDto getSubmissionDetailForAdmin(Long submissionId) {
        VerificationSubmission submission = requireSubmission(submissionId);
        return toAdminDto(submission);
    }

    @PreAuthorize("@perm.can(authentication, 'VERIFICATION_REVIEW', 'READ')")
    @Transactional
    public byte[] loadSubmissionPhotoForAdmin(Long submissionId, Long actorId) {
        User actor = requireActivePortalActor(actorId);
        VerificationSubmission submission = requireSubmission(submissionId);
        byte[] bytes = storageService.loadPrivateJpeg(submission.getStorageKey());

        boolean isModerator = "MODERATOR".equalsIgnoreCase(actor.getRole());
        String auditAction = isModerator ? "MODERATOR_PHOTO_VIEWED" : "ADMIN_PHOTO_VIEWED";
        String roleLabel = isModerator ? "Moderator" : "Administrator";

        recordAudit(
                submission.getId(),
                submission.getPropertyId(),
                actor.getId(),
                actor.getRole(),
                auditAction,
                roleLabel + " " + actor.getEmail() + " streamed private verification photo for submission #" + submission.getId()
        );
        return bytes;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public VerificationDtos.AdminVerificationSubmissionDto approveSubmission(Long submissionId, Long adminId, String note) {
        User admin = requireActiveAdmin(adminId);
        VerificationSubmission submission = requireSubmission(submissionId);
        if (!VerificationSubmission.STATUS_PENDING.equals(submission.getStatus())) {
            throw new ApiExceptions.ConflictException("Only PENDING_ADMIN_REVIEW submissions can be approved (current: " + submission.getStatus() + ").");
        }

        Property property = requireProperty(submission.getPropertyId());
        Instant now = Instant.now();
        String decisionNote = (note != null && !note.isBlank())
                ? note.trim()
                : "Live verification photo and approximate GPS reading approved by Administrator.";

        submission.setStatus(VerificationSubmission.STATUS_APPROVED);
        submission.setReviewedBy(admin.getId());
        submission.setReviewedAt(now);
        submission.setRejectionReason(null);
        submissionRepository.saveAndFlush(submission);

        // Authoritative transition: location_verified becomes true ONLY here
        property.setLocationVerified(true);
        property.setLegacyPreV5Verified(false);
        propertyRepository.saveAndFlush(property);

        updatePropertyImageStatus(submission.getNonce(), "VERIFIED");

        recordAudit(submission.getId(), property.getId(), admin.getId(), admin.getRole(),
                "SUBMISSION_APPROVED", decisionNote);
        logAdminAction(admin.getId(), "VERIFICATION_SUBMISSION_APPROVED", "VERIFICATION_SUBMISSION", submission.getId(),
                "Approved verification submission #" + submission.getId() + " for property #" + property.getId());

        notifyUser(
                submission.getUserId(),
                property.getId(),
                "Location & Photo Verification Approved",
                "Your live photo verification for \"" + property.getTitle() + "\" was approved by the Administrator.",
                "VERIFICATION_APPROVED"
        );

        return toAdminDto(submission);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public VerificationDtos.AdminVerificationSubmissionDto rejectSubmission(Long submissionId, Long adminId, String reason) {
        User admin = requireActiveAdmin(adminId);
        if (reason == null || reason.trim().length() < 5) {
            throw new ApiExceptions.BadRequestException("A rejection reason of at least 5 characters is mandatory.");
        }

        VerificationSubmission submission = requireSubmission(submissionId);
        if (!VerificationSubmission.STATUS_PENDING.equals(submission.getStatus())) {
            throw new ApiExceptions.ConflictException("Only PENDING_ADMIN_REVIEW submissions can be rejected (current: " + submission.getStatus() + ").");
        }

        Property property = requireProperty(submission.getPropertyId());
        Instant now = Instant.now();
        String cleanReason = reason.trim();

        submission.setStatus(VerificationSubmission.STATUS_REJECTED);
        submission.setReviewedBy(admin.getId());
        submission.setReviewedAt(now);
        submission.setRejectionReason(cleanReason);
        submissionRepository.saveAndFlush(submission);

        if (!submissionRepository.existsByPropertyIdAndStatus(property.getId(), VerificationSubmission.STATUS_APPROVED)) {
            property.setLocationVerified(false);
            propertyRepository.saveAndFlush(property);
        }

        updatePropertyImageStatus(submission.getNonce(), "REJECTED_LOCATION");

        recordAudit(submission.getId(), property.getId(), admin.getId(), admin.getRole(),
                "SUBMISSION_REJECTED", cleanReason);
        logAdminAction(admin.getId(), "VERIFICATION_SUBMISSION_REJECTED", "VERIFICATION_SUBMISSION", submission.getId(),
                "Rejected verification submission #" + submission.getId() + " for property #" + property.getId() + ". Reason: " + cleanReason);

        notifyUser(
                submission.getUserId(),
                property.getId(),
                "Location & Photo Verification Rejected",
                "Your live verification photo for \"" + property.getTitle() + "\" was rejected. Reason: " + cleanReason + " Please recapture a new live photo.",
                "VERIFICATION_REJECTED"
        );

        return toAdminDto(submission);
    }

    public double resolveConfiguredRadius(Property property) {
        Double fromSettings = readDoubleSetting(SETTING_RADIUS_KEY);
        double effective = fromSettings != null ? fromSettings : property.getGeofenceRadiusMeters();
        return geofenceValidationService.sanitizeRadius(effective);
    }

    public double resolveConfiguredAccuracy() {
        Double fromSettings = readDoubleSetting(SETTING_ACCURACY_KEY);
        return geofenceValidationService.sanitizeAccuracyThreshold(fromSettings);
    }

    public static boolean hasValidJpegMagicBytes(byte[] bytes) {
        return bytes != null
                && bytes.length >= 4
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF;
    }

    public static String computeSha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    private Double readDoubleSetting(String key) {
        return systemSettingRepository.findById(key)
                .map(SystemSetting::getSettingValue)
                .map(val -> {
                    try {
                        return Double.parseDouble(val.trim());
                    } catch (NumberFormatException ignored) {
                        return null;
                    }
                })
                .orElse(null);
    }

    private void updatePropertyImageStatus(String nonce, String status) {
        if (nonce == null || nonce.isBlank()) return;
        propertyImageRepository.findAll().stream()
                .filter(img -> nonce.equals(img.getCaptureNonce()))
                .forEach(img -> {
                    img.setVerificationStatus(status);
                    propertyImageRepository.save(img);
                });
    }

    private void saveGpsAttemptLog(
            Property property,
            Long userId,
            Double capturedLat,
            Double capturedLng,
            Double distanceMeters,
            double radius,
            Double accuracyMeters,
            double maxAccuracy,
            boolean isMock,
            String result,
            String reason
    ) {
        GpsVerificationLog logEntry = new GpsVerificationLog();
        logEntry.setPropertyId(property.getId());
        logEntry.setUserId(userId);
        logEntry.setRegisteredLat(property.getLatitude());
        logEntry.setRegisteredLng(property.getLongitude());
        logEntry.setCapturedLat(capturedLat);
        logEntry.setCapturedLng(capturedLng);
        logEntry.setDistanceMeters(distanceMeters);
        logEntry.setGeofenceRadiusMeters(radius);
        logEntry.setAccuracyMeters(accuracyMeters != null ? accuracyMeters.floatValue() : null);
        logEntry.setAccuracyThresholdMeters((float) maxAccuracy);
        logEntry.setMockDetected(isMock);
        logEntry.setResult(result);
        logEntry.setReason(reason);
        gpsLogRepository.save(logEntry);
    }

    private void recordAudit(
            Long submissionId,
            Long propertyId,
            Long actorUserId,
            String actorRole,
            String action,
            String details
    ) {
        VerificationAuditHistory entry = new VerificationAuditHistory();
        entry.setSubmissionId(submissionId);
        entry.setPropertyId(propertyId);
        entry.setActorUserId(actorUserId);
        entry.setActorRole(actorRole);
        entry.setAction(action);
        entry.setDetails(details);
        auditHistoryRepository.save(entry);
    }

    private void logAdminAction(Long adminId, String actionType, String targetType, Long targetId, String summary) {
        AdminActivityLog log = new AdminActivityLog();
        log.setAdminId(adminId);
        log.setActionType(actionType);
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setSummary(summary);
        adminActivityLogRepository.save(log);
    }

    private void notifySingleAdmin(Long propertyId, String title, String body) {
        userRepository.findFirstByRoleIgnoreCase("ADMIN").ifPresent(admin ->
                notifyUser(admin.getId(), propertyId, title, body, "VERIFICATION_SUBMITTED")
        );
    }

    private void notifyUser(Long userId, Long propertyId, String title, String body, String type) {
        Notification notification = new Notification();
        notification.setUserId(userId);
        notification.setRelatedPropertyId(propertyId);
        notification.setTitle(title);
        notification.setBody(body);
        notification.setType(type);
        notification.setRead(false);
        notificationRepository.save(notification);
    }

    private VerificationDtos.AdminVerificationSubmissionDto toAdminDto(VerificationSubmission sub) {
        Property property = requireProperty(sub.getPropertyId());
        User submitter = userRepository.findById(sub.getUserId()).orElse(null);
        User reviewer = sub.getReviewedBy() != null ? userRepository.findById(sub.getReviewedBy()).orElse(null) : null;
        double radius = resolveConfiguredRadius(property);
        double maxAccuracy = resolveConfiguredAccuracy();

        List<VerificationDtos.VerificationAuditEntryDto> auditEntries = auditHistoryRepository
                .findByPropertyIdOrderByCreatedAtDesc(property.getId())
                .stream()
                .map(a -> new VerificationDtos.VerificationAuditEntryDto(
                        a.getId(),
                        a.getSubmissionId(),
                        a.getPropertyId(),
                        a.getActorUserId(),
                        a.getActorRole(),
                        a.getAction(),
                        a.getDetails(),
                        a.getCreatedAt()
                ))
                .toList();

        return new VerificationDtos.AdminVerificationSubmissionDto(
                sub.getId(),
                property.getId(),
                property.getTitle(),
                property.getAddress(),
                property.getCity(),
                property.getLocality(),
                property.getLatitude(),
                property.getLongitude(),
                radius,
                maxAccuracy,
                sub.getUserId(),
                submitter != null ? submitter.getFullName() : "Unknown User",
                submitter != null ? submitter.getEmail() : "",
                sub.getLat(),
                sub.getLng(),
                sub.getAccuracy(),
                sub.getDistance(),
                sub.getSha256(),
                sub.getNonce(),
                sub.getCapturedAt(),
                sub.getReceivedAt(),
                sub.getStatus(),
                sub.getReviewedBy(),
                reviewer != null ? reviewer.getEmail() : null,
                sub.getReviewedAt(),
                sub.getRejectionReason(),
                "/api/v1/admin/verifications/" + sub.getId() + "/photo",
                auditEntries
        );
    }

    private User requireActiveUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("User account not found."));
        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Inactive or suspended accounts cannot perform verification actions.");
        }
        return user;
    }

    private User requireActiveAdmin(Long adminId) {
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ApiExceptions.ForbiddenOperationException("Administrator account not found."));
        if (!"ADMIN".equalsIgnoreCase(admin.getRole()) || !"ACTIVE".equalsIgnoreCase(admin.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Single designated ADMIN authorization is required.");
        }
        return admin;
    }

    private User requireActivePortalActor(Long actorId) {
        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> new ApiExceptions.ForbiddenOperationException("Portal account not found."));
        boolean portalRole = "ADMIN".equalsIgnoreCase(actor.getRole()) || "MODERATOR".equalsIgnoreCase(actor.getRole());
        if (!portalRole || !"ACTIVE".equalsIgnoreCase(actor.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Active ADMIN or authorized MODERATOR account is required.");
        }
        return actor;
    }

    private Property requireProperty(Long propertyId) {
        return propertyRepository.findById(propertyId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property not found."));
    }

    private VerificationSubmission requireSubmission(Long submissionId) {
        return submissionRepository.findById(submissionId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Verification submission not found."));
    }
}
