package com.outbroker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * Database-driven per-moderator, per-module dynamic permissions.
 * Each operation flag (READ, WRITE, CREATE, EDIT, MODIFY, DELETE) is strictly independent.
 * Approval/rejection privileges are NEVER represented here and remain ADMIN-only.
 */
@Entity
@Table(
        name = "moderator_module_permissions",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_moderator_module_perm",
                columnNames = {"moderator_user_id", "module_key"}
        )
)
public class ModeratorModulePermission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "moderator_user_id", nullable = false)
    private Long moderatorUserId;

    @Column(name = "module_key", nullable = false, length = 64)
    private String moduleKey;

    @Column(name = "can_read", nullable = false)
    private boolean canRead = false;

    @Column(name = "can_write", nullable = false)
    private boolean canWrite = false;

    @Column(name = "can_create", nullable = false)
    private boolean canCreate = false;

    @Column(name = "can_edit", nullable = false)
    private boolean canEdit = false;

    @Column(name = "can_modify", nullable = false)
    private boolean canModify = false;

    @Column(name = "can_delete", nullable = false)
    private boolean canDelete = false;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "granted_by_admin_id", nullable = false)
    private Long grantedByAdminId;

    @Column(name = "granted_at", nullable = false)
    private Instant grantedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "permission_version", nullable = false)
    private long permissionVersion = 1L;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.grantedAt == null) this.grantedAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public boolean isExpiredAt(Instant now) {
        return expiresAt != null && !expiresAt.isAfter(now);
    }

    public boolean hasExactOperation(String operation) {
        if (operation == null || !active) return false;
        return switch (operation.trim().toUpperCase()) {
            case "READ" -> canRead;
            case "WRITE" -> canWrite;
            case "CREATE" -> canCreate;
            case "EDIT" -> canEdit;
            case "MODIFY" -> canModify;
            case "DELETE" -> canDelete;
            default -> false;
        };
    }

    public void setExactOperation(String operation, boolean enabled) {
        if (operation == null) return;
        switch (operation.trim().toUpperCase()) {
            case "READ" -> this.canRead = enabled;
            case "WRITE" -> this.canWrite = enabled;
            case "CREATE" -> this.canCreate = enabled;
            case "EDIT" -> this.canEdit = enabled;
            case "MODIFY" -> this.canModify = enabled;
            case "DELETE" -> this.canDelete = enabled;
            default -> throw new IllegalArgumentException("Unsupported permission operation: " + operation);
        }
    }

    public boolean hasAnyFlagEnabled() {
        return canRead || canWrite || canCreate || canEdit || canModify || canDelete;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getModeratorUserId() { return moderatorUserId; }
    public void setModeratorUserId(Long moderatorUserId) { this.moderatorUserId = moderatorUserId; }
    public String getModuleKey() { return moduleKey; }
    public void setModuleKey(String moduleKey) { this.moduleKey = moduleKey; }
    public boolean isCanRead() { return canRead; }
    public void setCanRead(boolean canRead) { this.canRead = canRead; }
    public boolean isCanWrite() { return canWrite; }
    public void setCanWrite(boolean canWrite) { this.canWrite = canWrite; }
    public boolean isCanCreate() { return canCreate; }
    public void setCanCreate(boolean canCreate) { this.canCreate = canCreate; }
    public boolean isCanEdit() { return canEdit; }
    public void setCanEdit(boolean canEdit) { this.canEdit = canEdit; }
    public boolean isCanModify() { return canModify; }
    public void setCanModify(boolean canModify) { this.canModify = canModify; }
    public boolean isCanDelete() { return canDelete; }
    public void setCanDelete(boolean canDelete) { this.canDelete = canDelete; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Long getGrantedByAdminId() { return grantedByAdminId; }
    public void setGrantedByAdminId(Long grantedByAdminId) { this.grantedByAdminId = grantedByAdminId; }
    public Instant getGrantedAt() { return grantedAt; }
    public void setGrantedAt(Instant grantedAt) { this.grantedAt = grantedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public long getPermissionVersion() { return permissionVersion; }
    public void setPermissionVersion(long permissionVersion) { this.permissionVersion = permissionVersion; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
