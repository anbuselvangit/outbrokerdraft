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
@Table(name = "gps_verification_logs")
public class GpsVerificationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "property_id", nullable = false)
    private Long propertyId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "registered_lat", nullable = false)
    private double registeredLat;

    @Column(name = "registered_lng", nullable = false)
    private double registeredLng;

    @Column(name = "captured_lat")
    private Double capturedLat;

    @Column(name = "captured_lng")
    private Double capturedLng;

    @Column(name = "distance_meters")
    private Double distanceMeters;

    @Column(name = "geofence_radius_meters", nullable = false)
    private double geofenceRadiusMeters;

    @Column(name = "accuracy_meters")
    private Float accuracyMeters;

    @Column(name = "accuracy_threshold_meters", nullable = false)
    private float accuracyThresholdMeters;

    @Column(name = "is_mock_detected", nullable = false)
    private boolean mockDetected = false;

    @Column(nullable = false, length = 40)
    private String result;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getPropertyId() { return propertyId; }
    public void setPropertyId(Long propertyId) { this.propertyId = propertyId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public double getRegisteredLat() { return registeredLat; }
    public void setRegisteredLat(double registeredLat) { this.registeredLat = registeredLat; }
    public double getRegisteredLng() { return registeredLng; }
    public void setRegisteredLng(double registeredLng) { this.registeredLng = registeredLng; }
    public Double getCapturedLat() { return capturedLat; }
    public void setCapturedLat(Double capturedLat) { this.capturedLat = capturedLat; }
    public Double getCapturedLng() { return capturedLng; }
    public void setCapturedLng(Double capturedLng) { this.capturedLng = capturedLng; }
    public Double getDistanceMeters() { return distanceMeters; }
    public void setDistanceMeters(Double distanceMeters) { this.distanceMeters = distanceMeters; }
    public double getGeofenceRadiusMeters() { return geofenceRadiusMeters; }
    public void setGeofenceRadiusMeters(double geofenceRadiusMeters) { this.geofenceRadiusMeters = geofenceRadiusMeters; }
    public Float getAccuracyMeters() { return accuracyMeters; }
    public void setAccuracyMeters(Float accuracyMeters) { this.accuracyMeters = accuracyMeters; }
    public float getAccuracyThresholdMeters() { return accuracyThresholdMeters; }
    public void setAccuracyThresholdMeters(float accuracyThresholdMeters) { this.accuracyThresholdMeters = accuracyThresholdMeters; }
    public boolean isMockDetected() { return mockDetected; }
    public void setMockDetected(boolean mockDetected) { this.mockDetected = mockDetected; }
    public String getResult() { return result; }
    public void setResult(String result) { this.result = result; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public Instant getCreatedAt() { return createdAt; }
}
