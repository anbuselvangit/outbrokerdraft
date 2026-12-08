-- OUTBROKER Flyway Migration V6 (postgres-local parity):
-- 1. ADMIN-Controlled Dynamic Moderator RBAC (module catalog, per-moderator independent
--    READ/WRITE/CREATE/EDIT/MODIFY/DELETE permissions, permission request workflow,
--    and strictly append-only permission audit trail with PostgreSQL immutability trigger).
-- 2. Live Verification Hardening Alignment (REJECTED_PHOTO_TOO_LARGE log result +
--    zero-grandfathering reset so every listing requires manual ADMIN approval).
-- Preserves V1-V5 migrations, checksums, and uq_users_single_admin completely untouched.

-- 1. Permit MODERATOR role on users and add permission_version for immediate sync/invalidation
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check;
ALTER TABLE users
    ADD CONSTRAINT users_role_check CHECK (
        role IN ('TENANT', 'BUYER', 'OWNER', 'SELLER', 'BROKER', 'MODERATOR', 'ADMIN')
    );

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS permission_version BIGINT NOT NULL DEFAULT 1;

-- 2. Expand gps_verification_logs result check to distinguish oversized uploads (HTTP 413)
ALTER TABLE gps_verification_logs DROP CONSTRAINT IF EXISTS gps_verification_logs_result_check;
ALTER TABLE gps_verification_logs
    ADD CONSTRAINT gps_verification_logs_result_check CHECK (
        result IN (
            'VERIFIED', 'PENDING_ADMIN_REVIEW',
            'REJECTED_OUTSIDE_GEOFENCE', 'REJECTED_POOR_ACCURACY',
            'REJECTED_MOCK_GPS', 'REJECTED_PERMISSION_DENIED',
            'REJECTED_SUSPICIOUS_JUMP', 'REJECTED_REUSED_PHOTO',
            'REJECTED_STALE_FIX', 'REJECTED_INVALID_NONCE',
            'REJECTED_INVALID_IMAGE', 'REJECTED_PHOTO_TOO_LARGE'
        )
    );

-- 3. Zero-grandfathering reset: every listing without an ADMIN-approved V5 live verification
--    submission must undergo fresh CameraX capture and manual ADMIN approval.
INSERT INTO verification_audit_history (submission_id, property_id, actor_user_id, actor_role, action, details)
SELECT NULL,
       p.id,
       NULL,
       'SYSTEM',
       'RESET_PRE_V5_REQUIRES_MANUAL_APPROVAL',
       'Zero-grandfathering policy applied: property lacked an ADMIN-approved live verification submission; location_verified and verified_badge reset to FALSE and APPROVED status returned to PENDING_APPROVAL.'
FROM properties p
WHERE (
          p.legacy_pre_v5_verified = TRUE
          OR p.location_verified = TRUE
          OR p.verified_badge = TRUE
          OR p.status = 'APPROVED'
      )
  AND NOT EXISTS (
      SELECT 1
      FROM verification_submissions vs
      WHERE vs.property_id = p.id
        AND vs.status = 'APPROVED'
  );

UPDATE properties p
SET location_verified      = FALSE,
    verified_badge         = FALSE,
    legacy_pre_v5_verified = FALSE,
    status                 = CASE WHEN p.status = 'APPROVED' THEN 'PENDING_APPROVAL' ELSE p.status END
WHERE (
          p.legacy_pre_v5_verified = TRUE
          OR p.location_verified = TRUE
          OR p.verified_badge = TRUE
          OR p.status = 'APPROVED'
      )
  AND NOT EXISTS (
      SELECT 1
      FROM verification_submissions vs
      WHERE vs.property_id = p.id
        AND vs.status = 'APPROVED'
  );

-- 4. Permission modules catalog (ADMIN-only governance modules explicitly marked non-grantable)
CREATE TABLE IF NOT EXISTS permission_modules (
    module_key VARCHAR(64) PRIMARY KEY,
    display_name VARCHAR(120) NOT NULL,
    description TEXT NOT NULL,
    supports_read BOOLEAN NOT NULL DEFAULT TRUE,
    supports_write BOOLEAN NOT NULL DEFAULT FALSE,
    supports_create BOOLEAN NOT NULL DEFAULT FALSE,
    supports_edit BOOLEAN NOT NULL DEFAULT FALSE,
    supports_modify BOOLEAN NOT NULL DEFAULT FALSE,
    supports_delete BOOLEAN NOT NULL DEFAULT FALSE,
    allow_moderator_grant BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO permission_modules (
    module_key, display_name, description,
    supports_read, supports_write, supports_create, supports_edit, supports_modify, supports_delete,
    allow_moderator_grant
) VALUES
    ('VERIFICATION_REVIEW', 'Live Verification Review',
     'Inspect private CameraX live photos, geofence maps, GPS telemetry, and verification audit history. Approval and rejection remain strictly ADMIN-only.',
     TRUE, TRUE, TRUE, TRUE, TRUE, TRUE, TRUE),
    ('PROPERTY_QUEUE', 'Property Review Queue',
     'View property submissions, start/assign reviews, suspend/reactivate, or soft-delete listings if explicitly authorized. Listing approval/rejection remains strictly ADMIN-only.',
     TRUE, TRUE, TRUE, TRUE, TRUE, TRUE, TRUE),
    ('REPORTED_PROPERTIES', 'Reported Properties',
     'View user-flagged property reports and resolve/dismiss reports when explicitly authorized.',
     TRUE, TRUE, FALSE, TRUE, TRUE, FALSE, TRUE),
    ('DASHBOARD_OVERVIEW', 'Dashboard Overview',
     'View platform summary KPIs and recent pending queue overview.',
     TRUE, FALSE, FALSE, FALSE, FALSE, FALSE, TRUE),
    ('ANALYTICS', 'Platform Analytics',
     'View aggregated marketplace, role, city, and GPS verification analytics.',
     TRUE, FALSE, FALSE, FALSE, FALSE, FALSE, TRUE),
    ('ACTIVITY_LOGS', 'Activity Audit Logs',
     'Read-only view of administrative and moderation activity logs.',
     TRUE, FALSE, FALSE, FALSE, FALSE, FALSE, TRUE),
    ('USER_MANAGEMENT', 'User Management',
     'ADMIN-only user directory and suspension controls. Never grantable to moderators.',
     TRUE, TRUE, FALSE, TRUE, TRUE, FALSE, FALSE),
    ('MODERATOR_MANAGEMENT', 'Moderator & Permission Management',
     'ADMIN-only moderator provisioning, permission grants, request decisions, and revocations. Never grantable to moderators.',
     TRUE, TRUE, TRUE, TRUE, TRUE, TRUE, FALSE),
    ('SYSTEM_SETTINGS', 'System Configuration',
     'ADMIN-only platform geofence, accuracy, and governance settings. Never grantable to moderators.',
     TRUE, TRUE, FALSE, TRUE, TRUE, FALSE, FALSE)
ON CONFLICT (module_key) DO NOTHING;

-- 5. Per-moderator, per-module independent dynamic permissions (zero approval/rejection columns)
CREATE TABLE IF NOT EXISTS moderator_module_permissions (
    id BIGSERIAL PRIMARY KEY,
    moderator_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    module_key VARCHAR(64) NOT NULL REFERENCES permission_modules(module_key) ON DELETE RESTRICT,
    can_read BOOLEAN NOT NULL DEFAULT FALSE,
    can_write BOOLEAN NOT NULL DEFAULT FALSE,
    can_create BOOLEAN NOT NULL DEFAULT FALSE,
    can_edit BOOLEAN NOT NULL DEFAULT FALSE,
    can_modify BOOLEAN NOT NULL DEFAULT FALSE,
    can_delete BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    granted_by_admin_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    granted_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ,
    permission_version BIGINT NOT NULL DEFAULT 1,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_moderator_module_perm UNIQUE (moderator_user_id, module_key)
);

CREATE INDEX IF NOT EXISTS idx_mod_perm_moderator_active
    ON moderator_module_permissions (moderator_user_id, active);
CREATE INDEX IF NOT EXISTS idx_mod_perm_expires_at
    ON moderator_module_permissions (expires_at)
    WHERE expires_at IS NOT NULL AND active = TRUE;

-- 6. Moderator permission request & ADMIN decision workflow
CREATE TABLE IF NOT EXISTS moderator_permission_requests (
    id BIGSERIAL PRIMARY KEY,
    moderator_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    module_key VARCHAR(64) NOT NULL REFERENCES permission_modules(module_key) ON DELETE RESTRICT,
    requested_operation VARCHAR(32) NOT NULL CHECK (
        requested_operation IN ('READ', 'WRITE', 'CREATE', 'EDIT', 'MODIFY', 'DELETE')
    ),
    reason TEXT NOT NULL,
    requested_duration_hours INTEGER CHECK (
        requested_duration_hours IS NULL OR requested_duration_hours > 0
    ),
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING' CHECK (
        status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED', 'EXPIRED', 'REVOKED')
    ),
    reviewed_by_admin_id BIGINT REFERENCES users(id) ON DELETE RESTRICT,
    reviewed_at TIMESTAMPTZ,
    decision_reason TEXT,
    granted_operation VARCHAR(32) CHECK (
        granted_operation IS NULL
        OR granted_operation IN ('READ', 'WRITE', 'CREATE', 'EDIT', 'MODIFY', 'DELETE')
    ),
    granted_expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_mod_perm_req_status_time
    ON moderator_permission_requests (status, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_mod_perm_req_moderator_time
    ON moderator_permission_requests (moderator_user_id, created_at DESC);

-- 7. Strictly append-only permission audit log (protected by PostgreSQL trigger)
CREATE TABLE IF NOT EXISTS moderator_permission_audit_logs (
    id BIGSERIAL PRIMARY KEY,
    actor_user_id BIGINT REFERENCES users(id) ON DELETE RESTRICT,
    actor_role VARCHAR(32) NOT NULL,
    moderator_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    module_key VARCHAR(64),
    action_type VARCHAR(64) NOT NULL,
    related_request_id BIGINT REFERENCES moderator_permission_requests(id) ON DELETE RESTRICT,
    related_permission_id BIGINT REFERENCES moderator_module_permissions(id) ON DELETE RESTRICT,
    previous_values_json TEXT,
    new_values_json TEXT,
    reason TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_mod_perm_audit_moderator_time
    ON moderator_permission_audit_logs (moderator_user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_mod_perm_audit_time
    ON moderator_permission_audit_logs (created_at DESC);

CREATE OR REPLACE FUNCTION prevent_moderator_permission_audit_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'moderator_permission_audit_logs is strictly append-only; UPDATE and DELETE are prohibited';
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_moderator_perm_audit_immutable ON moderator_permission_audit_logs;
CREATE TRIGGER trg_moderator_perm_audit_immutable
    BEFORE UPDATE OR DELETE ON moderator_permission_audit_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_moderator_permission_audit_mutation();
