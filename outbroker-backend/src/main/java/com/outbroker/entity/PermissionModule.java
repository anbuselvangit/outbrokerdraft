package com.outbroker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "permission_modules")
public class PermissionModule {

    @Id
    @Column(name = "module_key", length = 64)
    private String moduleKey;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "supports_read", nullable = false)
    private boolean supportsRead = true;

    @Column(name = "supports_write", nullable = false)
    private boolean supportsWrite = false;

    @Column(name = "supports_create", nullable = false)
    private boolean supportsCreate = false;

    @Column(name = "supports_edit", nullable = false)
    private boolean supportsEdit = false;

    @Column(name = "supports_modify", nullable = false)
    private boolean supportsModify = false;

    @Column(name = "supports_delete", nullable = false)
    private boolean supportsDelete = false;

    @Column(name = "allow_moderator_grant", nullable = false)
    private boolean allowModeratorGrant = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public boolean supportsOperation(String op) {
        if (op == null) return false;
        return switch (op.trim().toUpperCase()) {
            case "READ" -> supportsRead;
            case "WRITE" -> supportsWrite;
            case "CREATE" -> supportsCreate;
            case "EDIT" -> supportsEdit;
            case "MODIFY" -> supportsModify;
            case "DELETE" -> supportsDelete;
            default -> false;
        };
    }

    public String getModuleKey() { return moduleKey; }
    public void setModuleKey(String moduleKey) { this.moduleKey = moduleKey; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public boolean isSupportsRead() { return supportsRead; }
    public void setSupportsRead(boolean supportsRead) { this.supportsRead = supportsRead; }
    public boolean isSupportsWrite() { return supportsWrite; }
    public void setSupportsWrite(boolean supportsWrite) { this.supportsWrite = supportsWrite; }
    public boolean isSupportsCreate() { return supportsCreate; }
    public void setSupportsCreate(boolean supportsCreate) { this.supportsCreate = supportsCreate; }
    public boolean isSupportsEdit() { return supportsEdit; }
    public void setSupportsEdit(boolean supportsEdit) { this.supportsEdit = supportsEdit; }
    public boolean isSupportsModify() { return supportsModify; }
    public void setSupportsModify(boolean supportsModify) { this.supportsModify = supportsModify; }
    public boolean isSupportsDelete() { return supportsDelete; }
    public void setSupportsDelete(boolean supportsDelete) { this.supportsDelete = supportsDelete; }
    public boolean isAllowModeratorGrant() { return allowModeratorGrant; }
    public void setAllowModeratorGrant(boolean allowModeratorGrant) { this.allowModeratorGrant = allowModeratorGrant; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
