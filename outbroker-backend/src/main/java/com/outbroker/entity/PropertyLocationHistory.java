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
@Table(name = "property_location_history")
public class PropertyLocationHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "property_id", nullable = false)
    private Long propertyId;

    @Column(name = "changed_by_user_id", nullable = false)
    private Long changedByUserId;

    @Column(name = "previous_lat")
    private Double previousLat;

    @Column(name = "previous_lng")
    private Double previousLng;

    @Column(name = "new_lat", nullable = false)
    private double newLat;

    @Column(name = "new_lng", nullable = false)
    private double newLng;

    @Column(name = "geofence_radius_meters", nullable = false)
    private double geofenceRadiusMeters;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public Long getPropertyId() { return propertyId; }
    public void setPropertyId(Long propertyId) { this.propertyId = propertyId; }
    public Long getChangedByUserId() { return changedByUserId; }
    public void setChangedByUserId(Long changedByUserId) { this.changedByUserId = changedByUserId; }
    public Double getPreviousLat() { return previousLat; }
    public void setPreviousLat(Double previousLat) { this.previousLat = previousLat; }
    public Double getPreviousLng() { return previousLng; }
    public void setPreviousLng(Double previousLng) { this.previousLng = previousLng; }
    public double getNewLat() { return newLat; }
    public void setNewLat(double newLat) { this.newLat = newLat; }
    public double getNewLng() { return newLng; }
    public void setNewLng(double newLng) { this.newLng = newLng; }
    public double getGeofenceRadiusMeters() { return geofenceRadiusMeters; }
    public void setGeofenceRadiusMeters(double geofenceRadiusMeters) { this.geofenceRadiusMeters = geofenceRadiusMeters; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public Instant getCreatedAt() { return createdAt; }
}
