-- OUTBROKER Flyway Migration V4: Non-Destructive Security Hardening, Property Approval Queue,
-- Offline Idempotency, Soft-Deletion Tombstoning & Immutable Audit History Protection.
-- Original V1-V3 migrations remain completely untouched to preserve Flyway checksums.

-- 1. Enforce strict single-administrator invariant & initial password rotation tracking
CREATE UNIQUE INDEX IF NOT EXISTS uq_users_single_admin
    ON users (UPPER(role))
    WHERE UPPER(role) = 'ADMIN';

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS must_change_password BOOLEAN NOT NULL DEFAULT FALSE;

-- 2. Bind access JWTs to revocable server sessions (immediate logout invalidation)
ALTER TABLE refresh_tokens
    ADD COLUMN IF NOT EXISTS session_jti VARCHAR(64);

CREATE INDEX IF NOT EXISTS idx_refresh_tokens_session_jti
    ON refresh_tokens (session_jti, revoked);

-- 3. Expand properties table for authoritative Property Approval Queue, Offline Idempotency & Soft Deletion
ALTER TABLE properties
    ADD COLUMN IF NOT EXISTS state VARCHAR(80) NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS submitted_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN IF NOT EXISTS review_started_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS approved_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS rejected_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS changes_requested_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS resubmitted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS assigned_admin_id BIGINT REFERENCES users(id),
    ADD COLUMN IF NOT EXISTS submission_count INT NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS client_submission_id VARCHAR(64),
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS deleted_by_admin_id BIGINT REFERENCES users(id),
    ADD COLUMN IF NOT EXISTS deletion_reason TEXT;

-- Preserve original submission timestamps for any pre-existing property rows
UPDATE properties
SET submitted_at = created_at
WHERE submitted_at > created_at;

-- Offline sync idempotency: prevent duplicate property rows per owner on mobile retries
CREATE UNIQUE INDEX IF NOT EXISTS uq_properties_owner_client_submission
    ON properties (owner_id, client_submission_id)
    WHERE client_submission_id IS NOT NULL;

-- Safely allow UNDER_REVIEW and DELETED (soft-delete tombstone) alongside all existing statuses
ALTER TABLE properties DROP CONSTRAINT IF EXISTS properties_status_check;
ALTER TABLE properties
    ADD CONSTRAINT properties_status_check CHECK (
        status IN (
            'DRAFT', 'PENDING_LOCATION_VERIFICATION', 'PENDING_APPROVAL',
            'UNDER_REVIEW', 'RESUBMITTED', 'APPROVED', 'CHANGES_REQUESTED',
            'REJECTED', 'SUSPENDED', 'SOLD_RENTED', 'DEACTIVATED', 'EXPIRED', 'DELETED'
        )
    );

CREATE INDEX IF NOT EXISTS idx_properties_queue_status_submitted
    ON properties (status, submitted_at ASC);
CREATE INDEX IF NOT EXISTS idx_properties_assigned_admin
    ON properties (assigned_admin_id, status);

-- 4. Expand property_documents for full Document Verification workflow
ALTER TABLE property_documents
    ADD COLUMN IF NOT EXISTS verified_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS rejection_reason TEXT;

ALTER TABLE property_documents DROP CONSTRAINT IF EXISTS property_documents_document_type_check;
ALTER TABLE property_documents
    ADD CONSTRAINT property_documents_document_type_check CHECK (
        document_type IN (
            'OWNERSHIP_DEED', 'PROPERTY_REGISTRATION', 'SUPPORTING_LEGAL',
            'IDENTITY_PROOF', 'ADDRESS_PROOF', 'OTHER'
        )
    );

ALTER TABLE property_documents DROP CONSTRAINT IF EXISTS property_documents_verification_status_check;
ALTER TABLE property_documents
    ADD CONSTRAINT property_documents_verification_status_check CHECK (
        verification_status IN (
            'NOT_SUBMITTED', 'PENDING', 'PENDING_VERIFICATION',
            'APPROVED', 'VERIFIED', 'REJECTED', 'RESUBMISSION_REQUIRED'
        )
    );

-- 5. Protect immutable audit, moderation, GPS, and document retention tables from cascading deletion
ALTER TABLE property_approval_history
    DROP CONSTRAINT IF EXISTS property_approval_history_property_id_fkey,
    ADD CONSTRAINT property_approval_history_property_id_fkey
        FOREIGN KEY (property_id) REFERENCES properties(id) ON DELETE RESTRICT;

ALTER TABLE gps_verification_logs
    DROP CONSTRAINT IF EXISTS gps_verification_logs_property_id_fkey,
    ADD CONSTRAINT gps_verification_logs_property_id_fkey
        FOREIGN KEY (property_id) REFERENCES properties(id) ON DELETE RESTRICT;

ALTER TABLE property_reports
    DROP CONSTRAINT IF EXISTS property_reports_property_id_fkey,
    ADD CONSTRAINT property_reports_property_id_fkey
        FOREIGN KEY (property_id) REFERENCES properties(id) ON DELETE RESTRICT;

ALTER TABLE property_documents
    DROP CONSTRAINT IF EXISTS property_documents_property_id_fkey,
    ADD CONSTRAINT property_documents_property_id_fkey
        FOREIGN KEY (property_id) REFERENCES properties(id) ON DELETE RESTRICT;

-- 6. Immutable document verification audit history (ON DELETE RESTRICT)
CREATE TABLE IF NOT EXISTS document_verification_history (
    id BIGSERIAL PRIMARY KEY,
    document_id BIGINT NOT NULL REFERENCES property_documents(id) ON DELETE RESTRICT,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE RESTRICT,
    admin_id BIGINT NOT NULL REFERENCES users(id),
    admin_email VARCHAR(160) NOT NULL,
    previous_status VARCHAR(32) NOT NULL,
    new_status VARCHAR(32) NOT NULL,
    reason TEXT,
    remarks TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_doc_verif_history_property
    ON document_verification_history (property_id, created_at DESC);

-- 7. Enrich permanent property_approval_history with admin_email and action_type
ALTER TABLE property_approval_history
    ADD COLUMN IF NOT EXISTS admin_email VARCHAR(160),
    ADD COLUMN IF NOT EXISTS action_type VARCHAR(40) NOT NULL DEFAULT 'STATUS_CHANGE';

CREATE INDEX IF NOT EXISTS idx_approval_history_property_time
    ON property_approval_history (property_id, created_at DESC);

-- 8. Property amenities join table (if not yet present)
CREATE TABLE IF NOT EXISTS property_amenities (
    id BIGSERIAL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE CASCADE,
    amenity VARCHAR(80) NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_property_amenities_property
    ON property_amenities (property_id);

-- 9. Enforce append-only immutability on admin_activity_logs at database level
CREATE OR REPLACE FUNCTION prevent_admin_activity_log_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'admin_activity_logs is strictly append-only and immutable';
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_admin_activity_logs_immutable ON admin_activity_logs;
CREATE TRIGGER trg_admin_activity_logs_immutable
    BEFORE UPDATE OR DELETE ON admin_activity_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_admin_activity_log_mutation();

-- 10. Document retention policy setting
INSERT INTO system_settings (setting_key, setting_value) VALUES
    ('document_retention_days', '365')
ON CONFLICT (setting_key) DO NOTHING;
