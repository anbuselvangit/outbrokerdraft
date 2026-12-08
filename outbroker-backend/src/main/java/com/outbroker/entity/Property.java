package com.outbroker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "properties")
public class Property {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 16)
    private String purpose; // RENT, SALE

    @Column(name = "property_type", nullable = false, length = 32)
    private String propertyType;

    @Column(name = "price_amount", nullable = false)
    private Long priceAmount;

    @Column(name = "deposit_amount", nullable = false)
    private Long depositAmount = 0L;

    @Column(nullable = false)
    private short bhk;

    @Column(nullable = false)
    private short bathrooms;

    @Column(name = "area_sqft", nullable = false)
    private int areaSqft;

    @Column(nullable = false, length = 32)
    private String furnishing;

    @Column(name = "tenant_preference", nullable = false, length = 32)
    private String tenantPreference = "ANY";

    @Column(name = "availability_date", nullable = false, length = 64)
    private String availabilityDate = "Immediate";

    @Column(name = "ownership_info", nullable = false, length = 160)
    private String ownershipInfo = "Freehold Direct Owner";

    @Column(nullable = false, length = 80)
    private String city;

    @Column(nullable = false, length = 80)
    private String state = "";

    @Column(nullable = false, length = 120)
    private String locality;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String address;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(name = "geofence_radius_meters", nullable = false)
    private double geofenceRadiusMeters = 50.0;

    @Column(name = "location_verified", nullable = false)
    private boolean locationVerified = false;

    @Column(name = "legacy_pre_v5_verified", nullable = false)
    private boolean legacyPreV5Verified = false;

    @Column(nullable = false, length = 40)
    private String status = "PENDING_APPROVAL";

    @Column(name = "verified_badge", nullable = false)
    private boolean verifiedBadge = false;

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(name = "reviewed_by_admin_id")
    private Long reviewedByAdminId;

    @Column(name = "assigned_admin_id")
    private Long assignedAdminId;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    @Column(name = "review_started_at")
    private Instant reviewStartedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "rejected_at")
    private Instant rejectedAt;

    @Column(name = "changes_requested_at")
    private Instant changesRequestedAt;

    @Column(name = "resubmitted_at")
    private Instant resubmittedAt;

    @Column(name = "submission_count", nullable = false)
    private int submissionCount = 1;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @Column(name = "client_submission_id", length = 64)
    private String clientSubmissionId;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "deleted_by_admin_id")
    private Long deletedByAdminId;

    @Column(name = "deletion_reason", columnDefinition = "TEXT")
    private String deletionReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.submittedAt == null) {
            this.submittedAt = now;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getOwnerId() { return ownerId; }
    public void setOwnerId(Long ownerId) { this.ownerId = ownerId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getPurpose() { return purpose; }
    public void setPurpose(String purpose) { this.purpose = purpose; }
    public String getPropertyType() { return propertyType; }
    public void setPropertyType(String propertyType) { this.propertyType = propertyType; }
    public Long getPriceAmount() { return priceAmount; }
    public void setPriceAmount(Long priceAmount) { this.priceAmount = priceAmount; }
    public Long getDepositAmount() { return depositAmount; }
    public void setDepositAmount(Long depositAmount) { this.depositAmount = depositAmount; }
    public short getBhk() { return bhk; }
    public void setBhk(short bhk) { this.bhk = bhk; }
    public short getBathrooms() { return bathrooms; }
    public void setBathrooms(short bathrooms) { this.bathrooms = bathrooms; }
    public int getAreaSqft() { return areaSqft; }
    public void setAreaSqft(int areaSqft) { this.areaSqft = areaSqft; }
    public String getFurnishing() { return furnishing; }
    public void setFurnishing(String furnishing) { this.furnishing = furnishing; }
    public String getTenantPreference() { return tenantPreference; }
    public void setTenantPreference(String tenantPreference) { this.tenantPreference = tenantPreference; }
    public String getAvailabilityDate() { return availabilityDate; }
    public void setAvailabilityDate(String availabilityDate) { this.availabilityDate = availabilityDate; }
    public String getOwnershipInfo() { return ownershipInfo; }
    public void setOwnershipInfo(String ownershipInfo) { this.ownershipInfo = ownershipInfo; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public String getLocality() { return locality; }
    public void setLocality(String locality) { this.locality = locality; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
    public double getGeofenceRadiusMeters() { return geofenceRadiusMeters; }
    public void setGeofenceRadiusMeters(double geofenceRadiusMeters) { this.geofenceRadiusMeters = geofenceRadiusMeters; }
    public boolean isLocationVerified() { return locationVerified; }
    public void setLocationVerified(boolean locationVerified) { this.locationVerified = locationVerified; }
    public boolean isLegacyPreV5Verified() { return legacyPreV5Verified; }
    public void setLegacyPreV5Verified(boolean legacyPreV5Verified) { this.legacyPreV5Verified = legacyPreV5Verified; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public boolean isVerifiedBadge() { return verifiedBadge; }
    public void setVerifiedBadge(boolean verifiedBadge) { this.verifiedBadge = verifiedBadge; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public Long getReviewedByAdminId() { return reviewedByAdminId; }
    public void setReviewedByAdminId(Long reviewedByAdminId) { this.reviewedByAdminId = reviewedByAdminId; }
    public Long getAssignedAdminId() { return assignedAdminId; }
    public void setAssignedAdminId(Long assignedAdminId) { this.assignedAdminId = assignedAdminId; }
    public Instant getSubmittedAt() { return submittedAt; }
    public Instant getReviewStartedAt() { return reviewStartedAt; }
    public void setReviewStartedAt(Instant reviewStartedAt) { this.reviewStartedAt = reviewStartedAt; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
    public Instant getApprovedAt() { return approvedAt; }
    public void setApprovedAt(Instant approvedAt) { this.approvedAt = approvedAt; }
    public Instant getRejectedAt() { return rejectedAt; }
    public void setRejectedAt(Instant rejectedAt) { this.rejectedAt = rejectedAt; }
    public Instant getChangesRequestedAt() { return changesRequestedAt; }
    public void setChangesRequestedAt(Instant changesRequestedAt) { this.changesRequestedAt = changesRequestedAt; }
    public Instant getResubmittedAt() { return resubmittedAt; }
    public void setResubmittedAt(Instant resubmittedAt) { this.resubmittedAt = resubmittedAt; }
    public int getSubmissionCount() { return submissionCount; }
    public void setSubmissionCount(int submissionCount) { this.submissionCount = submissionCount; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public String getClientSubmissionId() { return clientSubmissionId; }
    public void setClientSubmissionId(String clientSubmissionId) { this.clientSubmissionId = clientSubmissionId; }
    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
    public Long getDeletedByAdminId() { return deletedByAdminId; }
    public void setDeletedByAdminId(Long deletedByAdminId) { this.deletedByAdminId = deletedByAdminId; }
    public String getDeletionReason() { return deletionReason; }
    public void setDeletionReason(String deletionReason) { this.deletionReason = deletionReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
