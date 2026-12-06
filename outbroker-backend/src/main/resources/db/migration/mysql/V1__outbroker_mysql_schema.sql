-- OUTBROKER Flyway Migration (mysql profile): Independent MySQL 8+ Schema
-- Uses InnoDB + utf8mb4, generated column single-admin lock, offline deduplication index,
-- ON DELETE RESTRICT audit FKs, and append-only triggers on admin_activity_logs.

CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL,
    phone VARCHAR(24) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    city VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    phone_verified BOOLEAN NOT NULL DEFAULT FALSE,
    must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    admin_singleton_lock TINYINT GENERATED ALWAYS AS (CASE WHEN UPPER(role) = 'ADMIN' THEN 1 ELSE NULL END) STORED,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT uq_users_phone UNIQUE (phone),
    CONSTRAINT uq_users_single_admin UNIQUE (admin_singleton_lock),
    CONSTRAINT chk_users_role CHECK (role IN ('TENANT', 'BUYER', 'OWNER', 'SELLER', 'BROKER', 'ADMIN')),
    CONSTRAINT chk_users_status CHECK (status IN ('ACTIVE', 'SUSPENDED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE refresh_tokens (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_hash VARCHAR(128) NOT NULL,
    session_jti VARCHAR(64) NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_refresh_tokens_user (user_id, revoked),
    INDEX idx_refresh_tokens_session_jti (session_jti, revoked)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE password_reset_tokens (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    code_hash VARCHAR(128) NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_password_reset_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_password_reset_user (user_id, used)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE properties (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    purpose VARCHAR(16) NOT NULL,
    property_type VARCHAR(32) NOT NULL,
    price_amount BIGINT NOT NULL,
    deposit_amount BIGINT NOT NULL DEFAULT 0,
    bhk SMALLINT NOT NULL,
    bathrooms SMALLINT NOT NULL,
    area_sqft INT NOT NULL,
    furnishing VARCHAR(32) NOT NULL,
    tenant_preference VARCHAR(32) NOT NULL DEFAULT 'ANY',
    availability_date VARCHAR(64) NOT NULL DEFAULT 'Immediate',
    ownership_info VARCHAR(160) NOT NULL DEFAULT 'Freehold Direct Owner',
    city VARCHAR(80) NOT NULL,
    state VARCHAR(80) NOT NULL DEFAULT '',
    locality VARCHAR(120) NOT NULL,
    address TEXT NOT NULL,
    latitude DOUBLE NOT NULL,
    longitude DOUBLE NOT NULL,
    geofence_radius_meters DOUBLE NOT NULL DEFAULT 50.0,
    location_verified BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(40) NOT NULL DEFAULT 'PENDING_APPROVAL',
    verified_badge BOOLEAN NOT NULL DEFAULT FALSE,
    rejection_reason TEXT NULL,
    reviewed_by_admin_id BIGINT NULL,
    assigned_admin_id BIGINT NULL,
    submitted_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    review_started_at TIMESTAMP(6) NULL,
    reviewed_at TIMESTAMP(6) NULL,
    approved_at TIMESTAMP(6) NULL,
    rejected_at TIMESTAMP(6) NULL,
    changes_requested_at TIMESTAMP(6) NULL,
    resubmitted_at TIMESTAMP(6) NULL,
    submission_count INT NOT NULL DEFAULT 1,
    version BIGINT NOT NULL DEFAULT 0,
    client_submission_id VARCHAR(64) NULL,
    deleted_at TIMESTAMP(6) NULL,
    deleted_by_admin_id BIGINT NULL,
    deletion_reason TEXT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_properties_owner FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT fk_properties_reviewed_admin FOREIGN KEY (reviewed_by_admin_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT fk_properties_assigned_admin FOREIGN KEY (assigned_admin_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT fk_properties_deleted_admin FOREIGN KEY (deleted_by_admin_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT uq_properties_owner_client_submission UNIQUE (owner_id, client_submission_id),
    CONSTRAINT chk_properties_purpose CHECK (purpose IN ('RENT', 'SALE')),
    CONSTRAINT chk_properties_price CHECK (price_amount > 0),
    CONSTRAINT chk_properties_deposit CHECK (deposit_amount >= 0),
    CONSTRAINT chk_properties_bhk CHECK (bhk >= 0),
    CONSTRAINT chk_properties_bathrooms CHECK (bathrooms >= 0),
    CONSTRAINT chk_properties_area CHECK (area_sqft > 0),
    CONSTRAINT chk_properties_geofence CHECK (geofence_radius_meters BETWEEN 15.0 AND 500.0),
    CONSTRAINT chk_properties_status CHECK (
        status IN (
            'DRAFT', 'PENDING_LOCATION_VERIFICATION', 'PENDING_APPROVAL',
            'UNDER_REVIEW', 'RESUBMITTED', 'APPROVED', 'CHANGES_REQUESTED',
            'REJECTED', 'SUSPENDED', 'SOLD_RENTED', 'DEACTIVATED', 'EXPIRED', 'DELETED'
        )
    ),
    INDEX idx_properties_status_purpose_city (status, purpose, city),
    INDEX idx_properties_owner (owner_id),
    INDEX idx_properties_lat_lng (latitude, longitude),
    INDEX idx_properties_queue_status_submitted (status, submitted_at),
    INDEX idx_properties_assigned_admin (assigned_admin_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE property_amenities (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    property_id BIGINT NOT NULL,
    amenity VARCHAR(80) NOT NULL,
    CONSTRAINT fk_property_amenities_property FOREIGN KEY (property_id) REFERENCES properties(id) ON DELETE CASCADE,
    INDEX idx_property_amenities_property (property_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE property_images (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    property_id BIGINT NOT NULL,
    uploader_id BIGINT NOT NULL,
    image_url TEXT NOT NULL,
    is_cover BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INT NOT NULL DEFAULT 0,
    captured_lat DOUBLE NULL,
    captured_lng DOUBLE NULL,
    gps_accuracy_meters FLOAT NULL,
    distance_meters DOUBLE NULL,
    is_mock_location BOOLEAN NOT NULL DEFAULT FALSE,
    capture_nonce VARCHAR(128) NULL,
    verification_status VARCHAR(32) NOT NULL DEFAULT 'UNVERIFIED',
    captured_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uq_property_images_nonce UNIQUE (capture_nonce),
    CONSTRAINT fk_property_images_property FOREIGN KEY (property_id) REFERENCES properties(id) ON DELETE RESTRICT,
    CONSTRAINT fk_property_images_uploader FOREIGN KEY (uploader_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT chk_property_images_verif CHECK (verification_status IN ('VERIFIED', 'UNVERIFIED', 'REJECTED_LOCATION')),
    INDEX idx_property_images_property (property_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE gps_verification_logs (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    property_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    registered_lat DOUBLE NOT NULL,
    registered_lng DOUBLE NOT NULL,
    captured_lat DOUBLE NULL,
    captured_lng DOUBLE NULL,
    distance_meters DOUBLE NULL,
    geofence_radius_meters DOUBLE NOT NULL,
    accuracy_meters FLOAT NULL,
    accuracy_threshold_meters FLOAT NOT NULL,
    is_mock_detected BOOLEAN NOT NULL DEFAULT FALSE,
    result VARCHAR(40) NOT NULL,
    reason TEXT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_gps_logs_property FOREIGN KEY (property_id) REFERENCES properties(id) ON DELETE RESTRICT,
    CONSTRAINT fk_gps_logs_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT chk_gps_logs_result CHECK (
        result IN (
            'VERIFIED', 'REJECTED_OUTSIDE_GEOFENCE', 'REJECTED_POOR_ACCURACY',
            'REJECTED_MOCK_GPS', 'REJECTED_PERMISSION_DENIED',
            'REJECTED_SUSPICIOUS_JUMP', 'REJECTED_REUSED_PHOTO'
        )
    ),
    INDEX idx_gps_logs_property_time (property_id, created_at),
    INDEX idx_gps_logs_user_time (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE property_location_history (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    property_id BIGINT NOT NULL,
    changed_by_user_id BIGINT NOT NULL,
    previous_lat DOUBLE NULL,
    previous_lng DOUBLE NULL,
    new_lat DOUBLE NOT NULL,
    new_lng DOUBLE NOT NULL,
    geofence_radius_meters DOUBLE NOT NULL,
    note TEXT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_loc_history_property FOREIGN KEY (property_id) REFERENCES properties(id) ON DELETE RESTRICT,
    CONSTRAINT fk_loc_history_user FOREIGN KEY (changed_by_user_id) REFERENCES users(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE property_documents (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    property_id BIGINT NOT NULL,
    uploader_id BIGINT NOT NULL,
    document_type VARCHAR(40) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    mime_type VARCHAR(64) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    storage_object_key TEXT NOT NULL,
    verification_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    verified_by_admin_id BIGINT NULL,
    verified_at TIMESTAMP(6) NULL,
    rejection_reason TEXT NULL,
    admin_note TEXT NULL,
    uploaded_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_property_docs_property FOREIGN KEY (property_id) REFERENCES properties(id) ON DELETE RESTRICT,
    CONSTRAINT fk_property_docs_uploader FOREIGN KEY (uploader_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT fk_property_docs_admin FOREIGN KEY (verified_by_admin_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT chk_property_docs_type CHECK (
        document_type IN (
            'OWNERSHIP_DEED', 'PROPERTY_REGISTRATION', 'SUPPORTING_LEGAL',
            'IDENTITY_PROOF', 'ADDRESS_PROOF', 'OTHER'
        )
    ),
    CONSTRAINT chk_property_docs_size CHECK (file_size_bytes > 0 AND file_size_bytes <= 5242880),
    CONSTRAINT chk_property_docs_verif CHECK (
        verification_status IN (
            'NOT_SUBMITTED', 'PENDING', 'PENDING_VERIFICATION',
            'APPROVED', 'VERIFIED', 'REJECTED', 'RESUBMISSION_REQUIRED'
        )
    ),
    INDEX idx_property_docs_property (property_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE document_verification_history (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    document_id BIGINT NOT NULL,
    property_id BIGINT NOT NULL,
    admin_id BIGINT NOT NULL,
    admin_email VARCHAR(160) NOT NULL,
    previous_status VARCHAR(32) NOT NULL,
    new_status VARCHAR(32) NOT NULL,
    reason TEXT NULL,
    remarks TEXT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_doc_verif_hist_doc FOREIGN KEY (document_id) REFERENCES property_documents(id) ON DELETE RESTRICT,
    CONSTRAINT fk_doc_verif_hist_prop FOREIGN KEY (property_id) REFERENCES properties(id) ON DELETE RESTRICT,
    CONSTRAINT fk_doc_verif_hist_admin FOREIGN KEY (admin_id) REFERENCES users(id) ON DELETE RESTRICT,
    INDEX idx_doc_verif_history_property (property_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE property_approval_history (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    property_id BIGINT NOT NULL,
    admin_id BIGINT NULL,
    admin_email VARCHAR(160) NULL,
    action_type VARCHAR(40) NOT NULL DEFAULT 'STATUS_CHANGE',
    previous_status VARCHAR(40) NOT NULL,
    new_status VARCHAR(40) NOT NULL,
    decision_note TEXT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_approval_hist_prop FOREIGN KEY (property_id) REFERENCES properties(id) ON DELETE RESTRICT,
    CONSTRAINT fk_approval_hist_admin FOREIGN KEY (admin_id) REFERENCES users(id) ON DELETE RESTRICT,
    INDEX idx_approval_history_property_time (property_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE notifications (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    title VARCHAR(180) NOT NULL,
    body TEXT NOT NULL,
    type VARCHAR(40) NOT NULL,
    related_property_id BIGINT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_notifications_property FOREIGN KEY (related_property_id) REFERENCES properties(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE property_reports (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    property_id BIGINT NOT NULL,
    reporter_id BIGINT NOT NULL,
    reason_category VARCHAR(80) NOT NULL,
    details TEXT NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'OPEN',
    resolved_by_admin_id BIGINT NULL,
    resolution_note TEXT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_reports_property FOREIGN KEY (property_id) REFERENCES properties(id) ON DELETE RESTRICT,
    CONSTRAINT fk_reports_reporter FOREIGN KEY (reporter_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT fk_reports_admin FOREIGN KEY (resolved_by_admin_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT chk_reports_status CHECK (status IN ('OPEN', 'RESOLVED', 'DISMISSED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE admin_activity_logs (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    admin_id BIGINT NOT NULL,
    action_type VARCHAR(64) NOT NULL,
    target_type VARCHAR(32) NOT NULL,
    target_id BIGINT NOT NULL,
    summary TEXT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_admin_logs_admin FOREIGN KEY (admin_id) REFERENCES users(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TRIGGER trg_admin_activity_logs_no_update
BEFORE UPDATE ON admin_activity_logs
FOR EACH ROW
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'admin_activity_logs is strictly append-only and immutable';

CREATE TRIGGER trg_admin_activity_logs_no_delete
BEFORE DELETE ON admin_activity_logs
FOR EACH ROW
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'admin_activity_logs is strictly append-only and immutable';

CREATE TABLE system_settings (
    setting_key VARCHAR(80) NOT NULL PRIMARY KEY,
    setting_value TEXT NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT IGNORE INTO system_settings (setting_key, setting_value) VALUES
    ('default_geofence_radius_meters', '50'),
    ('max_gps_accuracy_threshold_meters', '20'),
    ('reapproval_on_critical_edit', 'true'),
    ('duplicate_radius_meters', '250'),
    ('listing_expiry_days', '90'),
    ('document_retention_days', '365');
