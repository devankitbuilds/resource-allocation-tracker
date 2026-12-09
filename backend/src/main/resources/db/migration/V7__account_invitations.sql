ALTER TABLE app_user
    ADD COLUMN temporary_password_expires_at TIMESTAMPTZ;

CREATE TABLE account_invitation (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    created_by BIGINT REFERENCES app_user(id) ON DELETE SET NULL,
    is_resend BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE INDEX idx_account_invitation_user_created_at
    ON account_invitation(user_id, created_at);
