package com.outbroker.service;

import com.outbroker.common.ApiExceptions;
import com.outbroker.dto.PropertyDtos;
import com.outbroker.entity.Property;
import com.outbroker.entity.PropertyImage;
import com.outbroker.entity.User;
import com.outbroker.repository.PropertyImageRepository;
import com.outbroker.repository.PropertyRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.storage.PrivatePhotoStorageService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Authoritative service for uploading and serving property house photographs.
 * - Stores binaries exclusively in PrivatePhotoStorageService (never inside PostgreSQL).
 * - Saves metadata in the existing property_images table with zero schema migrations.
 * - Enforces magic-byte validation (JPEG/PNG/WebP), 8 MB limit, and strict owner authorization on upload.
 * - Enforces server-authoritative visibility gating on reads:
 *     * APPROVED properties: house photos are publicly accessible to Discover / Android clients.
 *     * Unapproved properties (PENDING_APPROVAL, UNDER_REVIEW, REJECTED, etc.): strictly restricted
 *       to the property owner, active ADMIN, or MODERATOR with PROPERTY_QUEUE:READ (Cache-Control: no-store).
 */
@Service
public class PropertyImageService {

    public static final String PRIVATE_KEY_PREFIX = "private:";
    public static final long MAX_HOUSE_PHOTO_BYTES = 8L * 1024L * 1024L;
    public static final int MAX_PHOTOS_PER_PROPERTY = 10;

    private final PropertyRepository propertyRepository;
    private final PropertyImageRepository propertyImageRepository;
    private final UserRepository userRepository;
    private final PrivatePhotoStorageService privatePhotoStorageService;
    private final ModeratorPermissionService moderatorPermissionService;

    public PropertyImageService(
            PropertyRepository propertyRepository,
            PropertyImageRepository propertyImageRepository,
            UserRepository userRepository,
            PrivatePhotoStorageService privatePhotoStorageService,
            ModeratorPermissionService moderatorPermissionService
    ) {
        this.propertyRepository = propertyRepository;
        this.propertyImageRepository = propertyImageRepository;
        this.userRepository = userRepository;
        this.privatePhotoStorageService = privatePhotoStorageService;
        this.moderatorPermissionService = moderatorPermissionService;
    }

    public record LoadedPropertyImage(byte[] bytes, String contentType, boolean approvedPublic) {}

    public static String toContentApiPath(Long propertyId, Long imageId) {
        return "/api/v1/properties/" + propertyId + "/images/" + imageId + "/content";
    }

    public static String toPublicOrAuthUrl(PropertyImage image) {
        if (image == null || image.getImageUrl() == null) {
            return "";
        }
        String raw = image.getImageUrl().trim();
        if (raw.startsWith(PRIVATE_KEY_PREFIX)) {
            return toContentApiPath(image.getPropertyId(), image.getId());
        }
        return raw;
    }

    @Transactional
    public PropertyDtos.PropertyImageDto uploadHousePhoto(
            Long uploaderUserId,
            Long propertyId,
            MultipartFile file,
            Boolean isCover
    ) {
        User uploader = userRepository.findById(uploaderUserId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("User account not found."));
        if (!"ACTIVE".equalsIgnoreCase(uploader.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Suspended accounts cannot upload property photos.");
        }
        if (!uploader.isEmailVerified()) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Please verify your email address via OTP before uploading property photos."
            );
        }

        Property property = propertyRepository.findById(propertyId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property not found."));
        if (!property.getOwnerId().equals(uploader.getId())) {
            throw new ApiExceptions.ForbiddenOperationException("You can only upload photos for your own property listings.");
        }
        if ("DELETED".equalsIgnoreCase(property.getStatus())) {
            throw new ApiExceptions.ConflictException("Cannot upload photos to a deleted property.");
        }

        List<PropertyImage> existing = propertyImageRepository.findByPropertyIdOrderBySortOrderAscIdAsc(propertyId);
        if (existing.size() >= MAX_PHOTOS_PER_PROPERTY) {
            throw new ApiExceptions.BadRequestException(
                    "Maximum of " + MAX_PHOTOS_PER_PROPERTY + " house photos allowed per property."
            );
        }

        if (file == null || file.isEmpty()) {
            throw new ApiExceptions.BadRequestException("House photo file is required.");
        }
        if (file.getSize() > MAX_HOUSE_PHOTO_BYTES) {
            throw new ApiExceptions.BadRequestException("House photo exceeds the maximum allowed size of 8 MB.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ApiExceptions.BadRequestException("Unable to read uploaded house photo.");
        }
        if (bytes.length == 0 || bytes.length > MAX_HOUSE_PHOTO_BYTES) {
            throw new ApiExceptions.BadRequestException("House photo must be between 1 byte and 8 MB.");
        }

        DetectedImageFormat format = detectMagicBytes(bytes);
        if (format == null) {
            throw new ApiExceptions.BadRequestException(
                    "Unsupported image format. Please upload a valid JPEG, PNG, or WebP house photograph."
            );
        }

        String storageKey = "property-images/" + propertyId + "/" + UUID.randomUUID() + format.extension();
        privatePhotoStorageService.storePrivateObject(storageKey, bytes, format.contentType());

        boolean markAsCover = existing.isEmpty() || Boolean.TRUE.equals(isCover);
        if (markAsCover && !existing.isEmpty()) {
            for (PropertyImage prev : existing) {
                if (prev.isCover()) {
                    prev.setCover(false);
                    propertyImageRepository.save(prev);
                }
            }
        }

        PropertyImage entity = new PropertyImage();
        entity.setPropertyId(propertyId);
        entity.setUploaderId(uploader.getId());
        entity.setImageUrl(PRIVATE_KEY_PREFIX + storageKey);
        entity.setCover(markAsCover);
        entity.setSortOrder(existing.size());
        entity.setVerificationStatus("UNVERIFIED");

        PropertyImage saved = propertyImageRepository.saveAndFlush(entity);
        return new PropertyDtos.PropertyImageDto(
                saved.getId(),
                toContentApiPath(propertyId, saved.getId()),
                saved.isCover(),
                saved.getSortOrder(),
                saved.getVerificationStatus(),
                saved.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public LoadedPropertyImage loadHousePhotoContent(
            Long propertyId,
            Long imageId,
            Authentication authentication
    ) {
        Property property = propertyRepository.findById(propertyId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property not found."));
        PropertyImage image = propertyImageRepository.findById(imageId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Property photo not found."));
        if (!image.getPropertyId().equals(property.getId())) {
            throw new ApiExceptions.ResourceNotFoundException("Property photo not found.");
        }

        boolean isApproved = "APPROVED".equalsIgnoreCase(property.getStatus());
        if (!isApproved) {
            if (authentication == null
                    || !authentication.isAuthenticated()
                    || !(authentication.getPrincipal() instanceof Long requesterId)) {
                throw new ApiExceptions.UnauthorizedException(
                        "Authentication is required to view photos of unapproved properties."
                );
            }
            if (!canViewUnapprovedPropertyImage(property, requesterId)) {
                throw new ApiExceptions.ForbiddenOperationException(
                        "Access denied: house photos remain private until the property is approved by an Administrator."
                );
            }
        }

        String rawUrl = image.getImageUrl();
        if (rawUrl == null || !rawUrl.startsWith(PRIVATE_KEY_PREFIX)) {
            throw new ApiExceptions.ResourceNotFoundException("Stored house photo binary is unavailable.");
        }
        String storageKey = rawUrl.substring(PRIVATE_KEY_PREFIX.length());
        byte[] bytes = privatePhotoStorageService.loadPrivateObject(storageKey);

        DetectedImageFormat detected = detectMagicBytes(bytes);
        String contentType = detected != null ? detected.contentType() : guessContentTypeFromKey(storageKey);
        return new LoadedPropertyImage(bytes, contentType, isApproved);
    }

    private boolean canViewUnapprovedPropertyImage(Property property, Long requesterId) {
        if (property.getOwnerId().equals(requesterId)) {
            return true;
        }
        User actor = userRepository.findById(requesterId).orElse(null);
        if (actor == null || !"ACTIVE".equalsIgnoreCase(actor.getStatus())) {
            return false;
        }
        if ("ADMIN".equalsIgnoreCase(actor.getRole())) {
            return true;
        }
        if ("MODERATOR".equalsIgnoreCase(actor.getRole()) && moderatorPermissionService != null) {
            return moderatorPermissionService.hasPermission(actor.getId(), "PROPERTY_QUEUE", "READ");
        }
        return false;
    }

    private record DetectedImageFormat(String contentType, String extension) {}

    public static DetectedImageFormat detectMagicBytes(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return null;
        }
        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return new DetectedImageFormat("image/jpeg", ".jpg");
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A) {
            return new DetectedImageFormat("image/png", ".png");
        }
        // WebP: RIFF....WEBP
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return new DetectedImageFormat("image/webp", ".webp");
        }
        return null;
    }

    private static String guessContentTypeFromKey(String storageKey) {
        String lower = storageKey.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        return "image/jpeg";
    }
}
