package com.outbroker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Strictly append-only permission audit log protected by PostgreSQL BEFORE UPDATE OR DELETE trigger.
 */
@Entity
@Table(name = "moderator_permission_audit_logs")
public class ModeratorPermissionAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "actor_user_id")
    private Long actorUserId;

    @Column(name = "actor_role", nullable = false, length = 32)
    private String actorRole;

    @Column(name = "moderator_user_id", nullable = false)
    private Long moderatorUserId;

    @Column(name = "module_key", length = 64)
    private String moduleKey;

    @Column(name = "action_type", nullable = false, length = 64)
    private String actionType;

    @Column(name = "related_request_id")
    private Long relatedRequestId;

    @Column(name = "related_permission_id")
    private Long relatedPermissionId;

    @Column(name = "previous_values_json", columnDefinition = "TEXT")
    private String previousValuesJson;

    @Column(name = "new_values_json", columnDefinition = "TEXT")
    private String newValuesJson;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getActorUserId() { return actorUserId; }
    public void setActorUserId(Long actorUserId) { this.actorUserId = actorUserId; }
    public String getActorRole() { return actorRole; }
    public void setActorRole(String actorRole) { this.actorRole = actorRole; }
    public Long getModeratorUserId() { return moderatorUserId; }
    public void setModeratorUserId(Long moderatorUserId) { this.moderatorUserId = moderatorUserId; }
    public String getModuleKey() { return moduleKey; }
    public void setModuleKey(String moduleKey) { this.moduleKey = moduleKey; }
    public String getActionType() { return actionType; }
    public void setActionType(String actionType) { this.actionType = actionType; }
    public Long getRelatedRequestId() { return relatedRequestId; }
    public void setRelatedRequestId(Long relatedRequestId) { this.relatedRequestId = relatedRequestId; }
    public Long getRelatedPermissionId() { return relatedPermissionId; }
    public void setRelatedPermissionId(Long relatedPermissionId) { this.relatedPermissionId = relatedPermissionId; }
    public String getPreviousValuesJson() { return previousValuesJson; }
    public void setPreviousValuesJson(String previousValuesJson) { this.previousValuesJson = previousValuesJson; }
    public String getNewValuesJson() { return newValuesJson; }
    public void setNewValuesJson(String newValuesJson) { this.newValuesJson = newValuesJson; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
