package com.outbroker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "moderator_permission_requests")
public class ModeratorPermissionRequest {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_CANCELLED = "CANCELLED";
    public static final String STATUS_EXPIRED = "EXPIRED";
    public static final String STATUS_REVOKED = "REVOKED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "moderator_user_id", nullable = false)
    private Long moderatorUserId;

    @Column(name = "module_key", nullable = false, length = 64)
    private String moduleKey;

    @Column(name = "requested_operation", nullable = false, length = 32)
    private String requestedOperation;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "requested_duration_hours")
    private Integer requestedDurationHours;

    @Column(nullable = false, length = 32)
    private String status = STATUS_PENDING;

    @Column(name = "reviewed_by_admin_id")
    private Long reviewedByAdminId;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "decision_reason", columnDefinition = "TEXT")
    private String decisionReason;

    @Column(name = "granted_operation", length = 32)
    private String grantedOperation;

    @Column(name = "granted_expires_at")
    private Instant grantedExpiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getModeratorUserId() { return moderatorUserId; }
    public void setModeratorUserId(Long moderatorUserId) { this.moderatorUserId = moderatorUserId; }
    public String getModuleKey() { return moduleKey; }
    public void setModuleKey(String moduleKey) { this.moduleKey = moduleKey; }
    public String getRequestedOperation() { return requestedOperation; }
    public void setRequestedOperation(String requestedOperation) { this.requestedOperation = requestedOperation; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public Integer getRequestedDurationHours() { return requestedDurationHours; }
    public void setRequestedDurationHours(Integer requestedDurationHours) { this.requestedDurationHours = requestedDurationHours; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getReviewedByAdminId() { return reviewedByAdminId; }
    public void setReviewedByAdminId(Long reviewedByAdminId) { this.reviewedByAdminId = reviewedByAdminId; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getDecisionReason() { return decisionReason; }
    public void setDecisionReason(String decisionReason) { this.decisionReason = decisionReason; }
    public String getGrantedOperation() { return grantedOperation; }
    public void setGrantedOperation(String grantedOperation) { this.grantedOperation = grantedOperation; }
    public Instant getGrantedExpiresAt() { return grantedExpiresAt; }
    public void setGrantedExpiresAt(Instant grantedExpiresAt) { this.grantedExpiresAt = grantedExpiresAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
