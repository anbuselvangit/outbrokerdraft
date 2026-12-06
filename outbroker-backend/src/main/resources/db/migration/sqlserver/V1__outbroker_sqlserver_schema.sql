-- OUTBROKER Flyway Migration (sqlserver profile): Independent Microsoft SQL Server 2019/2022 Schema
-- Uses BIGINT IDENTITY(1,1), DATETIMEOFFSET(6), filtered unique single-admin lock,
-- filtered offline deduplication index, ON DELETE NO ACTION audit FKs, and INSTEAD OF immutability trigger.

CREATE TABLE users (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    full_name NVARCHAR(120) NOT NULL,
    email NVARCHAR(160) NOT NULL UNIQUE,
    phone NVARCHAR(24) NOT NULL UNIQUE,
    password_hash NVARCHAR(255) NOT NULL,
    role NVARCHAR(20) NOT NULL CHECK (role IN ('TENANT', 'BUYER', 'OWNER', 'SELLER', 'BROKER', 'ADMIN')),
    status NVARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    city NVARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    email_verified BIT NOT NULL DEFAULT 0,
    phone_verified BIT NOT NULL DEFAULT 0,
    must_change_password BIT NOT NULL DEFAULT 0,
    created_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME(),
    updated_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME()
);

CREATE UNIQUE INDEX uq_users_single_admin
    ON users (role)
    WHERE role = 'ADMIN';

CREATE TABLE refresh_tokens (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash NVARCHAR(128) NOT NULL UNIQUE,
    session_jti NVARCHAR(64) NULL,
    expires_at DATETIMEOFFSET(6) NOT NULL,
    revoked BIT NOT NULL DEFAULT 0,
    created_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME()
);

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id, revoked);
CREATE INDEX idx_refresh_tokens_session_jti ON refresh_tokens (session_jti, revoked);

CREATE TABLE password_reset_tokens (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    code_hash NVARCHAR(128) NOT NULL,
    expires_at DATETIMEOFFSET(6) NOT NULL,
    used BIT NOT NULL DEFAULT 0,
    created_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME()
);

CREATE INDEX idx_password_reset_user ON password_reset_tokens (user_id, used);

CREATE TABLE properties (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id) ON DELETE NO ACTION,
    title NVARCHAR(200) NOT NULL,
    description NVARCHAR(MAX) NOT NULL,
    purpose NVARCHAR(16) NOT NULL CHECK (purpose IN ('RENT', 'SALE')),
    property_type NVARCHAR(32) NOT NULL,
    price_amount BIGINT NOT NULL CHECK (price_amount > 0),
    deposit_amount BIGINT NOT NULL DEFAULT 0 CHECK (deposit_amount >= 0),
    bhk SMALLINT NOT NULL CHECK (bhk >= 0),
    bathrooms SMALLINT NOT NULL CHECK (bathrooms >= 0),
    area_sqft INT NOT NULL CHECK (area_sqft > 0),
    furnishing NVARCHAR(32) NOT NULL,
    tenant_preference NVARCHAR(32) NOT NULL DEFAULT 'ANY',
    availability_date NVARCHAR(64) NOT NULL DEFAULT 'Immediate',
    ownership_info NVARCHAR(160) NOT NULL DEFAULT 'Freehold Direct Owner',
    city NVARCHAR(80) NOT NULL,
    state NVARCHAR(80) NOT NULL DEFAULT '',
    locality NVARCHAR(120) NOT NULL,
    address NVARCHAR(MAX) NOT NULL,
    latitude FLOAT NOT NULL,
    longitude FLOAT NOT NULL,
    geofence_radius_meters FLOAT NOT NULL DEFAULT 50.0 CHECK (geofence_radius_meters BETWEEN 15.0 AND 500.0),
    location_verified BIT NOT NULL DEFAULT 0,
    status NVARCHAR(40) NOT NULL DEFAULT 'PENDING_APPROVAL' CHECK (
        status IN (
            'DRAFT', 'PENDING_LOCATION_VERIFICATION', 'PENDING_APPROVAL',
            'UNDER_REVIEW', 'RESUBMITTED', 'APPROVED', 'CHANGES_REQUESTED',
            'REJECTED', 'SUSPENDED', 'SOLD_RENTED', 'DEACTIVATED', 'EXPIRED', 'DELETED'
        )
    ),
    verified_badge BIT NOT NULL DEFAULT 0,
    rejection_reason NVARCHAR(MAX) NULL,
    reviewed_by_admin_id BIGINT NULL REFERENCES users(id) ON DELETE NO ACTION,
    assigned_admin_id BIGINT NULL REFERENCES users(id) ON DELETE NO ACTION,
    submitted_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME(),
    review_started_at DATETIMEOFFSET(6) NULL,
    reviewed_at DATETIMEOFFSET(6) NULL,
    approved_at DATETIMEOFFSET(6) NULL,
    rejected_at DATETIMEOFFSET(6) NULL,
    changes_requested_at DATETIMEOFFSET(6) NULL,
    resubmitted_at DATETIMEOFFSET(6) NULL,
    submission_count INT NOT NULL DEFAULT 1,
    version BIGINT NOT NULL DEFAULT 0,
    client_submission_id NVARCHAR(64) NULL,
    deleted_at DATETIMEOFFSET(6) NULL,
    deleted_by_admin_id BIGINT NULL REFERENCES users(id) ON DELETE NO ACTION,
    deletion_reason NVARCHAR(MAX) NULL,
    created_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME(),
    updated_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME()
);

CREATE INDEX idx_properties_status_purpose_city ON properties (status, purpose, city);
CREATE INDEX idx_properties_owner ON properties (owner_id);
CREATE INDEX idx_properties_lat_lng ON properties (latitude, longitude);
CREATE INDEX idx_properties_queue_status_submitted ON properties (status, submitted_at ASC);
CREATE INDEX idx_properties_assigned_admin ON properties (assigned_admin_id, status);
CREATE UNIQUE INDEX uq_properties_owner_client_submission
    ON properties (owner_id, client_submission_id)
    WHERE client_submission_id IS NOT NULL;

CREATE TABLE property_amenities (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE CASCADE,
    amenity NVARCHAR(80) NOT NULL
);

CREATE INDEX idx_property_amenities_property ON property_amenities (property_id);

CREATE TABLE property_images (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE NO ACTION,
    uploader_id BIGINT NOT NULL REFERENCES users(id) ON DELETE NO ACTION,
    image_url NVARCHAR(MAX) NOT NULL,
    is_cover BIT NOT NULL DEFAULT 0,
    sort_order INT NOT NULL DEFAULT 0,
    captured_lat FLOAT NULL,
    captured_lng FLOAT NULL,
    gps_accuracy_meters REAL NULL,
    distance_meters FLOAT NULL,
    is_mock_location BIT NOT NULL DEFAULT 0,
    capture_nonce NVARCHAR(128) NULL,
    verification_status NVARCHAR(32) NOT NULL DEFAULT 'UNVERIFIED' CHECK (
        verification_status IN ('VERIFIED', 'UNVERIFIED', 'REJECTED_LOCATION')
    ),
    captured_at DATETIMEOFFSET(6) NULL,
    created_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME()
);

CREATE UNIQUE INDEX uq_property_images_nonce ON property_images (capture_nonce) WHERE capture_nonce IS NOT NULL;
CREATE INDEX idx_property_images_property ON property_images (property_id);

CREATE TABLE gps_verification_logs (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE NO ACTION,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE NO ACTION,
    registered_lat FLOAT NOT NULL,
    registered_lng FLOAT NOT NULL,
    captured_lat FLOAT NULL,
    captured_lng FLOAT NULL,
    distance_meters FLOAT NULL,
    geofence_radius_meters FLOAT NOT NULL,
    accuracy_meters REAL NULL,
    accuracy_threshold_meters REAL NOT NULL,
    is_mock_detected BIT NOT NULL DEFAULT 0,
    result NVARCHAR(40) NOT NULL CHECK (
        result IN (
            'VERIFIED', 'REJECTED_OUTSIDE_GEOFENCE', 'REJECTED_POOR_ACCURACY',
            'REJECTED_MOCK_GPS', 'REJECTED_PERMISSION_DENIED',
            'REJECTED_SUSPICIOUS_JUMP', 'REJECTED_REUSED_PHOTO'
        )
    ),
    reason NVARCHAR(MAX) NOT NULL,
    created_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME()
);

CREATE INDEX idx_gps_logs_property_time ON gps_verification_logs (property_id, created_at DESC);
CREATE INDEX idx_gps_logs_user_time ON gps_verification_logs (user_id, created_at DESC);

CREATE TABLE property_location_history (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE NO ACTION,
    changed_by_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE NO ACTION,
    previous_lat FLOAT NULL,
    previous_lng FLOAT NULL,
    new_lat FLOAT NOT NULL,
    new_lng FLOAT NOT NULL,
    geofence_radius_meters FLOAT NOT NULL,
    note NVARCHAR(MAX) NOT NULL,
    created_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME()
);

CREATE TABLE property_documents (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE NO ACTION,
    uploader_id BIGINT NOT NULL REFERENCES users(id) ON DELETE NO ACTION,
    document_type NVARCHAR(40) NOT NULL CHECK (
        document_type IN (
            'OWNERSHIP_DEED', 'PROPERTY_REGISTRATION', 'SUPPORTING_LEGAL',
            'IDENTITY_PROOF', 'ADDRESS_PROOF', 'OTHER'
        )
    ),
    file_name NVARCHAR(255) NOT NULL,
    mime_type NVARCHAR(64) NOT NULL,
    file_size_bytes BIGINT NOT NULL CHECK (file_size_bytes > 0 AND file_size_bytes <= 5242880),
    storage_object_key NVARCHAR(MAX) NOT NULL,
    verification_status NVARCHAR(24) NOT NULL DEFAULT 'PENDING' CHECK (
        verification_status IN (
            'NOT_SUBMITTED', 'PENDING', 'PENDING_VERIFICATION',
            'APPROVED', 'VERIFIED', 'REJECTED', 'RESUBMISSION_REQUIRED'
        )
    ),
    verified_by_admin_id BIGINT NULL REFERENCES users(id) ON DELETE NO ACTION,
    verified_at DATETIMEOFFSET(6) NULL,
    rejection_reason NVARCHAR(MAX) NULL,
    admin_note NVARCHAR(MAX) NULL,
    uploaded_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME()
);

CREATE INDEX idx_property_docs_property ON property_documents (property_id);

CREATE TABLE document_verification_history (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    document_id BIGINT NOT NULL REFERENCES property_documents(id) ON DELETE NO ACTION,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE NO ACTION,
    admin_id BIGINT NOT NULL REFERENCES users(id) ON DELETE NO ACTION,
    admin_email NVARCHAR(160) NOT NULL,
    previous_status NVARCHAR(32) NOT NULL,
    new_status NVARCHAR(32) NOT NULL,
    reason NVARCHAR(MAX) NULL,
    remarks NVARCHAR(MAX) NULL,
    created_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME()
);

CREATE INDEX idx_doc_verif_history_property ON document_verification_history (property_id, created_at DESC);

CREATE TABLE property_approval_history (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE NO ACTION,
    admin_id BIGINT NULL REFERENCES users(id) ON DELETE NO ACTION,
    admin_email NVARCHAR(160) NULL,
    action_type NVARCHAR(40) NOT NULL DEFAULT 'STATUS_CHANGE',
    previous_status NVARCHAR(40) NOT NULL,
    new_status NVARCHAR(40) NOT NULL,
    decision_note NVARCHAR(MAX) NOT NULL,
    created_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME()
);

CREATE INDEX idx_approval_history_property_time ON property_approval_history (property_id, created_at DESC);

CREATE TABLE notifications (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title NVARCHAR(180) NOT NULL,
    body NVARCHAR(MAX) NOT NULL,
    type NVARCHAR(40) NOT NULL,
    related_property_id BIGINT NULL REFERENCES properties(id) ON DELETE SET NULL,
    is_read BIT NOT NULL DEFAULT 0,
    created_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME()
);

CREATE TABLE property_reports (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE NO ACTION,
    reporter_id BIGINT NOT NULL REFERENCES users(id) ON DELETE NO ACTION,
    reason_category NVARCHAR(80) NOT NULL,
    details NVARCHAR(MAX) NOT NULL,
    status NVARCHAR(24) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'RESOLVED', 'DISMISSED')),
    resolved_by_admin_id BIGINT NULL REFERENCES users(id) ON DELETE NO ACTION,
    resolution_note NVARCHAR(MAX) NULL,
    created_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME()
);

CREATE TABLE admin_activity_logs (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    admin_id BIGINT NOT NULL REFERENCES users(id) ON DELETE NO ACTION,
    action_type NVARCHAR(64) NOT NULL,
    target_type NVARCHAR(32) NOT NULL,
    target_id BIGINT NOT NULL,
    summary NVARCHAR(MAX) NOT NULL,
    created_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME()
);

CREATE TABLE system_settings (
    setting_key NVARCHAR(80) NOT NULL PRIMARY KEY,
    setting_value NVARCHAR(MAX) NOT NULL,
    updated_at DATETIMEOFFSET(6) NOT NULL DEFAULT SYSUTCDATETIME()
);

INSERT INTO system_settings (setting_key, setting_value) VALUES
    ('default_geofence_radius_meters', '50'),
    ('max_gps_accuracy_threshold_meters', '20'),
    ('reapproval_on_critical_edit', 'true'),
    ('duplicate_radius_meters', '250'),
    ('listing_expiry_days', '90'),
    ('document_retention_days', '365');
GO

CREATE TRIGGER trg_admin_activity_logs_immutable
ON admin_activity_logs
INSTEAD OF UPDATE, DELETE
AS
BEGIN
    SET NOCOUNT ON;
    THROW 51000, 'admin_activity_logs is strictly append-only and immutable', 1;
END;
GO
