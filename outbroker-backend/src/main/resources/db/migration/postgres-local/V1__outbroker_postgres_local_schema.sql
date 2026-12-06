-- OUTBROKER Flyway Migration (postgres-local profile): Standalone Standard PostgreSQL Schema
-- Requires NO PostGIS extension. Uses standard DOUBLE PRECISION latitude/longitude + B-Tree indexes
-- with application-side Haversine geofencing and full JPA entity parity.

CREATE TABLE IF NOT EXISTS users (
    id BIGSERIAL PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL UNIQUE,
    phone VARCHAR(24) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL CHECK (role IN ('TENANT', 'BUYER', 'OWNER', 'SELLER', 'BROKER', 'ADMIN')),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    city VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    phone_verified BOOLEAN NOT NULL DEFAULT FALSE,
    must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_users_single_admin
    ON users (UPPER(role))
    WHERE UPPER(role) = 'ADMIN';

CREATE TABLE IF NOT EXISTS refresh_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    session_jti VARCHAR(64),
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_refresh_tokens_user ON refresh_tokens (user_id, revoked);
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_session_jti ON refresh_tokens (session_jti, revoked);

CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    code_hash VARCHAR(128) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_password_reset_user ON password_reset_tokens (user_id, used);

CREATE TABLE IF NOT EXISTS properties (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    purpose VARCHAR(16) NOT NULL CHECK (purpose IN ('RENT', 'SALE')),
    property_type VARCHAR(32) NOT NULL,
    price_amount BIGINT NOT NULL CHECK (price_amount > 0),
    deposit_amount BIGINT NOT NULL DEFAULT 0 CHECK (deposit_amount >= 0),
    bhk SMALLINT NOT NULL CHECK (bhk >= 0),
    bathrooms SMALLINT NOT NULL CHECK (bathrooms >= 0),
    area_sqft INT NOT NULL CHECK (area_sqft > 0),
    furnishing VARCHAR(32) NOT NULL,
    tenant_preference VARCHAR(32) NOT NULL DEFAULT 'ANY',
    availability_date VARCHAR(64) NOT NULL DEFAULT 'Immediate',
    ownership_info VARCHAR(160) NOT NULL DEFAULT 'Freehold Direct Owner',
    city VARCHAR(80) NOT NULL,
    state VARCHAR(80) NOT NULL DEFAULT '',
    locality VARCHAR(120) NOT NULL,
    address TEXT NOT NULL,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    geofence_radius_meters DOUBLE PRECISION NOT NULL DEFAULT 50.0 CHECK (geofence_radius_meters BETWEEN 15.0 AND 500.0),
    location_verified BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(40) NOT NULL DEFAULT 'PENDING_APPROVAL' CHECK (
        status IN (
            'DRAFT', 'PENDING_LOCATION_VERIFICATION', 'PENDING_APPROVAL',
            'UNDER_REVIEW', 'RESUBMITTED', 'APPROVED', 'CHANGES_REQUESTED',
            'REJECTED', 'SUSPENDED', 'SOLD_RENTED', 'DEACTIVATED', 'EXPIRED', 'DELETED'
        )
    ),
    verified_badge BOOLEAN NOT NULL DEFAULT FALSE,
    rejection_reason TEXT,
    reviewed_by_admin_id BIGINT REFERENCES users(id),
    assigned_admin_id BIGINT REFERENCES users(id),
    submitted_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    review_started_at TIMESTAMPTZ,
    reviewed_at TIMESTAMPTZ,
    approved_at TIMESTAMPTZ,
    rejected_at TIMESTAMPTZ,
    changes_requested_at TIMESTAMPTZ,
    resubmitted_at TIMESTAMPTZ,
    submission_count INT NOT NULL DEFAULT 1,
    version BIGINT NOT NULL DEFAULT 0,
    client_submission_id VARCHAR(64),
    deleted_at TIMESTAMPTZ,
    deleted_by_admin_id BIGINT REFERENCES users(id),
    deletion_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_properties_status_purpose_city ON properties (status, purpose, city);
CREATE INDEX IF NOT EXISTS idx_properties_owner ON properties (owner_id);
CREATE INDEX IF NOT EXISTS idx_properties_lat_lng ON properties (latitude, longitude);
CREATE INDEX IF NOT EXISTS idx_properties_queue_status_submitted ON properties (status, submitted_at ASC);
CREATE INDEX IF NOT EXISTS idx_properties_assigned_admin ON properties (assigned_admin_id, status);
CREATE UNIQUE INDEX IF NOT EXISTS uq_properties_owner_client_submission
    ON properties (owner_id, client_submission_id)
    WHERE client_submission_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS property_amenities (
    id BIGSERIAL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE CASCADE,
    amenity VARCHAR(80) NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_property_amenities_property ON property_amenities (property_id);

CREATE TABLE IF NOT EXISTS property_images (
    id BIGSERIAL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE RESTRICT,
    uploader_id BIGINT NOT NULL REFERENCES users(id),
    image_url TEXT NOT NULL,
    is_cover BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INT NOT NULL DEFAULT 0,
    captured_lat DOUBLE PRECISION,
    captured_lng DOUBLE PRECISION,
    gps_accuracy_meters REAL,
    distance_meters DOUBLE PRECISION,
    is_mock_location BOOLEAN NOT NULL DEFAULT FALSE,
    capture_nonce VARCHAR(128) UNIQUE,
    verification_status VARCHAR(32) NOT NULL DEFAULT 'UNVERIFIED' CHECK (
        verification_status IN ('VERIFIED', 'UNVERIFIED', 'REJECTED_LOCATION')
    ),
    captured_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_property_images_property ON property_images (property_id);

CREATE TABLE IF NOT EXISTS gps_verification_logs (
    id BIGSERIAL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE RESTRICT,
    user_id BIGINT NOT NULL REFERENCES users(id),
    registered_lat DOUBLE PRECISION NOT NULL,
    registered_lng DOUBLE PRECISION NOT NULL,
    captured_lat DOUBLE PRECISION,
    captured_lng DOUBLE PRECISION,
    distance_meters DOUBLE PRECISION,
    geofence_radius_meters DOUBLE PRECISION NOT NULL,
    accuracy_meters REAL,
    accuracy_threshold_meters REAL NOT NULL,
    is_mock_detected BOOLEAN NOT NULL DEFAULT FALSE,
    result VARCHAR(40) NOT NULL CHECK (
        result IN (
            'VERIFIED', 'REJECTED_OUTSIDE_GEOFENCE', 'REJECTED_POOR_ACCURACY',
            'REJECTED_MOCK_GPS', 'REJECTED_PERMISSION_DENIED',
            'REJECTED_SUSPICIOUS_JUMP', 'REJECTED_REUSED_PHOTO'
        )
    ),
    reason TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_gps_logs_property_time ON gps_verification_logs (property_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_gps_logs_user_time ON gps_verification_logs (user_id, created_at DESC);

CREATE TABLE IF NOT EXISTS property_location_history (
    id BIGSERIAL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE RESTRICT,
    changed_by_user_id BIGINT NOT NULL REFERENCES users(id),
    previous_lat DOUBLE PRECISION,
    previous_lng DOUBLE PRECISION,
    new_lat DOUBLE PRECISION NOT NULL,
    new_lng DOUBLE PRECISION NOT NULL,
    geofence_radius_meters DOUBLE PRECISION NOT NULL,
    note TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS property_documents (
    id BIGSERIAL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE RESTRICT,
    uploader_id BIGINT NOT NULL REFERENCES users(id),
    document_type VARCHAR(40) NOT NULL CHECK (
        document_type IN (
            'OWNERSHIP_DEED', 'PROPERTY_REGISTRATION', 'SUPPORTING_LEGAL',
            'IDENTITY_PROOF', 'ADDRESS_PROOF', 'OTHER'
        )
    ),
    file_name VARCHAR(255) NOT NULL,
    mime_type VARCHAR(64) NOT NULL,
    file_size_bytes BIGINT NOT NULL CHECK (file_size_bytes > 0 AND file_size_bytes <= 5242880),
    storage_object_key TEXT NOT NULL,
    verification_status VARCHAR(24) NOT NULL DEFAULT 'PENDING' CHECK (
        verification_status IN (
            'NOT_SUBMITTED', 'PENDING', 'PENDING_VERIFICATION',
            'APPROVED', 'VERIFIED', 'REJECTED', 'RESUBMISSION_REQUIRED'
        )
    ),
    verified_by_admin_id BIGINT REFERENCES users(id),
    verified_at TIMESTAMPTZ,
    rejection_reason TEXT,
    admin_note TEXT,
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_property_docs_property ON property_documents (property_id);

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

CREATE INDEX IF NOT EXISTS idx_doc_verif_history_property ON document_verification_history (property_id, created_at DESC);

CREATE TABLE IF NOT EXISTS property_approval_history (
    id BIGSERIAL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE RESTRICT,
    admin_id BIGINT REFERENCES users(id),
    admin_email VARCHAR(160),
    action_type VARCHAR(40) NOT NULL DEFAULT 'STATUS_CHANGE',
    previous_status VARCHAR(40) NOT NULL,
    new_status VARCHAR(40) NOT NULL,
    decision_note TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_approval_history_property_time ON property_approval_history (property_id, created_at DESC);

CREATE TABLE IF NOT EXISTS notifications (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(180) NOT NULL,
    body TEXT NOT NULL,
    type VARCHAR(40) NOT NULL,
    related_property_id BIGINT REFERENCES properties(id) ON DELETE SET NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS property_reports (
    id BIGSERIAL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE RESTRICT,
    reporter_id BIGINT NOT NULL REFERENCES users(id),
    reason_category VARCHAR(80) NOT NULL,
    details TEXT NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'RESOLVED', 'DISMISSED')),
    resolved_by_admin_id BIGINT REFERENCES users(id),
    resolution_note TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS admin_activity_logs (
    id BIGSERIAL PRIMARY KEY,
    admin_id BIGINT NOT NULL REFERENCES users(id),
    action_type VARCHAR(64) NOT NULL,
    target_type VARCHAR(32) NOT NULL,
    target_id BIGINT NOT NULL,
    summary TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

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

CREATE TABLE IF NOT EXISTS system_settings (
    setting_key VARCHAR(80) PRIMARY KEY,
    setting_value TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO system_settings (setting_key, setting_value) VALUES
    ('default_geofence_radius_meters', '50'),
    ('max_gps_accuracy_threshold_meters', '20'),
    ('reapproval_on_critical_edit', 'true'),
    ('duplicate_radius_meters', '250'),
    ('listing_expiry_days', '90'),
    ('document_retention_days', '365')
ON CONFLICT (setting_key) DO NOTHING;
