package com.outbroker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "property_images")
public class PropertyImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "property_id", nullable = false)
    private Long propertyId;

    @Column(name = "uploader_id", nullable = false)
    private Long uploaderId;

    @Column(name = "image_url", nullable = false, columnDefinition = "TEXT")
    private String imageUrl;

    @Column(name = "is_cover", nullable = false)
    private boolean cover = false;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 0;

    @Column(name = "captured_lat")
    private Double capturedLat;

    @Column(name = "captured_lng")
    private Double capturedLng;

    @Column(name = "gps_accuracy_meters")
    private Float gpsAccuracyMeters;

    @Column(name = "distance_meters")
    private Double distanceMeters;

    @Column(name = "is_mock_location", nullable = false)
    private boolean mockLocation = false;

    @Column(name = "capture_nonce", unique = true, length = 128)
    private String captureNonce;

    @Column(name = "verification_status", nullable = false, length = 32)
    private String verificationStatus = "UNVERIFIED";

    @Column(name = "captured_at")
    private Instant capturedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getPropertyId() { return propertyId; }
    public void setPropertyId(Long propertyId) { this.propertyId = propertyId; }
    public Long getUploaderId() { return uploaderId; }
    public void setUploaderId(Long uploaderId) { this.uploaderId = uploaderId; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public boolean isCover() { return cover; }
    public void setCover(boolean cover) { this.cover = cover; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public Double getCapturedLat() { return capturedLat; }
    public void setCapturedLat(Double capturedLat) { this.capturedLat = capturedLat; }
    public Double getCapturedLng() { return capturedLng; }
    public void setCapturedLng(Double capturedLng) { this.capturedLng = capturedLng; }
    public Float getGpsAccuracyMeters() { return gpsAccuracyMeters; }
    public void setGpsAccuracyMeters(Float gpsAccuracyMeters) { this.gpsAccuracyMeters = gpsAccuracyMeters; }
    public Double getDistanceMeters() { return distanceMeters; }
    public void setDistanceMeters(Double distanceMeters) { this.distanceMeters = distanceMeters; }
    public boolean isMockLocation() { return mockLocation; }
    public void setMockLocation(boolean mockLocation) { this.mockLocation = mockLocation; }
    public String getCaptureNonce() { return captureNonce; }
    public void setCaptureNonce(String captureNonce) { this.captureNonce = captureNonce; }
    public String getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(String verificationStatus) { this.verificationStatus = verificationStatus; }
    public Instant getCapturedAt() { return capturedAt; }
    public void setCapturedAt(Instant capturedAt) { this.capturedAt = capturedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
