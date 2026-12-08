-- OUTBROKER Flyway Migration V5 (postgres-local): Server-Authoritative Live Photo & GPS Verification,
-- Single-Use Challenges, Immutable Audit Triggers, Account Soft-Deletion Protection,
-- and Deterministic Legacy Verification Transition.
-- Preserves V1 postgres-local migration untouched.
-- Preserves strict single-ADMIN invariant (uq_users_single_admin); no MODERATOR role added.

-- 1. Account soft-deletion / PII anonymization support on users (compatible with append-only audit FKs)
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

ALTER TABLE users DROP CONSTRAINT IF EXISTS users_status_check;
ALTER TABLE users
    ADD CONSTRAINT users_status_check CHECK (status IN ('ACTIVE', 'SUSPENDED', 'DELETED'));

-- 2. Legacy grandfathering marker on properties
ALTER TABLE properties
    ADD COLUMN IF NOT EXISTS legacy_pre_v5_verified BOOLEAN NOT NULL DEFAULT FALSE;

-- 3. Single-use live verification challenges (10-minute TTL, rate-limited & anti-hoarding)
CREATE TABLE IF NOT EXISTS verification_challenges (
    id BIGSERIAL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE RESTRICT,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    nonce VARCHAR(128) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    invalidated_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_verif_challenges_user_prop_time
    ON verification_challenges (user_id, property_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_verif_challenges_user_time
    ON verification_challenges (user_id, created_at DESC);

-- 4. Server-validated live photo + GPS verification submissions (private storage keys only, global SHA-256 uniqueness)
CREATE TABLE IF NOT EXISTS verification_submissions (
    id BIGSERIAL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE RESTRICT,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    storage_key VARCHAR(255) NOT NULL UNIQUE,
    sha256 CHAR(64) NOT NULL UNIQUE,
    lat DOUBLE PRECISION NOT NULL,
    lng DOUBLE PRECISION NOT NULL,
    accuracy REAL NOT NULL,
    distance DOUBLE PRECISION NOT NULL,
    captured_at TIMESTAMPTZ NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    nonce VARCHAR(128) NOT NULL UNIQUE,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING_ADMIN_REVIEW' CHECK (
        status IN ('PENDING_ADMIN_REVIEW', 'APPROVED', 'REJECTED')
    ),
    reviewed_by BIGINT REFERENCES users(id) ON DELETE RESTRICT,
    reviewed_at TIMESTAMPTZ,
    rejection_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_verif_submissions_property_time
    ON verification_submissions (property_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_verif_submissions_status_time
    ON verification_submissions (status, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_verif_submissions_user_time
    ON verification_submissions (user_id, created_at DESC);

-- 5. Strictly append-only verification audit history (submissions, authenticated photo views, approvals, rejections, resets)
CREATE TABLE IF NOT EXISTS verification_audit_history (
    id BIGSERIAL PRIMARY KEY,
    submission_id BIGINT REFERENCES verification_submissions(id) ON DELETE RESTRICT,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE RESTRICT,
    actor_user_id BIGINT REFERENCES users(id) ON DELETE RESTRICT,
    actor_role VARCHAR(32) NOT NULL,
    action VARCHAR(64) NOT NULL,
    details TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_verif_audit_property_time
    ON verification_audit_history (property_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_verif_audit_submission_time
    ON verification_audit_history (submission_id, created_at DESC);

-- 6. Protect immutable audit and location history tables against user or property hard deletion
ALTER TABLE gps_verification_logs
    DROP CONSTRAINT IF EXISTS gps_verification_logs_user_id_fkey,
    ADD CONSTRAINT gps_verification_logs_user_id_fkey
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT;

ALTER TABLE property_location_history
    DROP CONSTRAINT IF EXISTS property_location_history_property_id_fkey,
    ADD CONSTRAINT property_location_history_property_id_fkey
        FOREIGN KEY (property_id) REFERENCES properties(id) ON DELETE RESTRICT;

ALTER TABLE property_location_history
    DROP CONSTRAINT IF EXISTS property_location_history_changed_by_user_id_fkey,
    ADD CONSTRAINT property_location_history_changed_by_user_id_fkey
        FOREIGN KEY (changed_by_user_id) REFERENCES users(id) ON DELETE RESTRICT;

-- 7. Expand gps_verification_logs result check to capture stale fixes, invalid nonces, invalid JPEGs, and pending review passes
ALTER TABLE gps_verification_logs DROP CONSTRAINT IF EXISTS gps_verification_logs_result_check;
ALTER TABLE gps_verification_logs
    ADD CONSTRAINT gps_verification_logs_result_check CHECK (
        result IN (
            'VERIFIED', 'PENDING_ADMIN_REVIEW',
            'REJECTED_OUTSIDE_GEOFENCE', 'REJECTED_POOR_ACCURACY',
            'REJECTED_MOCK_GPS', 'REJECTED_PERMISSION_DENIED',
            'REJECTED_SUSPICIOUS_JUMP', 'REJECTED_REUSED_PHOTO',
            'REJECTED_STALE_FIX', 'REJECTED_INVALID_NONCE', 'REJECTED_INVALID_IMAGE'
        )
    );

-- 8. Database-level immutability triggers blocking UPDATE and DELETE on verification_audit_history & gps_verification_logs
CREATE OR REPLACE FUNCTION prevent_verification_audit_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'verification_audit_history is strictly append-only; UPDATE and DELETE are prohibited';
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_verification_audit_history_immutable ON verification_audit_history;
CREATE TRIGGER trg_verification_audit_history_immutable
    BEFORE UPDATE OR DELETE ON verification_audit_history
    FOR EACH ROW EXECUTE FUNCTION prevent_verification_audit_mutation();

CREATE OR REPLACE FUNCTION prevent_gps_verification_log_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'gps_verification_logs is strictly append-only; UPDATE and DELETE are prohibited';
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_gps_verification_logs_immutable ON gps_verification_logs;
CREATE TRIGGER trg_gps_verification_logs_immutable
    BEFORE UPDATE OR DELETE ON gps_verification_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_gps_verification_log_mutation();

-- 9. Deterministic legacy transition for pre-V5 properties:
--    (a) Live APPROVED listings with location_verified=TRUE are grandfathered until coordinates change.
UPDATE properties
SET legacy_pre_v5_verified = TRUE
WHERE location_verified = TRUE AND status = 'APPROVED';

INSERT INTO verification_audit_history (submission_id, property_id, actor_user_id, actor_role, action, details)
SELECT NULL, p.id, NULL, 'SYSTEM', 'LEGACY_PRE_V5_GRANDFATHERED',
       'Pre-V5 already-APPROVED property preserved as grandfathered; any future coordinate change requires full CameraX + Admin-approved verification.'
FROM properties p
WHERE p.legacy_pre_v5_verified = TRUE;

--    (b) Unapproved listings with location_verified=TRUE under the legacy unverified path are reset to FALSE.
INSERT INTO verification_audit_history (submission_id, property_id, actor_user_id, actor_role, action, details)
SELECT NULL, p.id, NULL, 'SYSTEM', 'RESET_PRE_V5_UNVERIFIED_SUBMISSION',
       'Pre-V5 unapproved listing had location_verified=TRUE without an admin-approved V5 submission; reset to FALSE.'
FROM properties p
WHERE p.location_verified = TRUE AND p.status <> 'APPROVED';

UPDATE properties
SET location_verified = FALSE
WHERE location_verified = TRUE AND status <> 'APPROVED';
