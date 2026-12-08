-- OUTBROKER Flyway Migration V7 (postgres-local): Password Reset Attempt Tracking & Email OTP Verification Tokens
-- Strictly additive migration (V1-V6 remain completely untouched; zero data deletion or reset).

ALTER TABLE password_reset_tokens
    ADD COLUMN IF NOT EXISTS attempt_count INT NOT NULL DEFAULT 0 CHECK (attempt_count >= 0);

CREATE TABLE IF NOT EXISTS email_otp_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    code_hash VARCHAR(128) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    attempt_count INT NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_email_otp_tokens_user_active
    ON email_otp_tokens (user_id, used, created_at DESC);
