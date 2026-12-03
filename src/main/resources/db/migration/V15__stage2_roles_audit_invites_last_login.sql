ALTER TABLE users
    ADD COLUMN IF NOT EXISTS last_login_at TIMESTAMP;

DO $$
DECLARE
    role_check_name text;
BEGIN
    SELECT con.conname
    INTO role_check_name
    FROM pg_constraint con
    JOIN pg_class rel ON rel.oid = con.conrelid
    JOIN pg_namespace nsp ON nsp.oid = rel.relnamespace
    WHERE nsp.nspname = current_schema()
      AND rel.relname = 'users'
      AND con.contype = 'c'
      AND pg_get_constraintdef(con.oid) LIKE '%role%';

    IF role_check_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE users DROP CONSTRAINT %I', role_check_name);
    END IF;
END $$;

ALTER TABLE users
    ADD CONSTRAINT users_role_check
        CHECK (role IN ('ADMIN', 'HOTEL_ADMIN', 'MANAGER', 'ACCOUNTANT', 'RECEPTIONIST', 'HOUSEKEEPING', 'VIEWER'));

CREATE TABLE IF NOT EXISTS audit_log (
    id BIGSERIAL PRIMARY KEY,
    occurred_at TIMESTAMP NOT NULL DEFAULT NOW(),
    actor_user_id BIGINT,
    actor_email VARCHAR(254),
    actor_role VARCHAR(50),
    hotel_id BIGINT,
    action VARCHAR(120) NOT NULL,
    target_type VARCHAR(120),
    target_id VARCHAR(120),
    details TEXT,
    ip_address VARCHAR(64)
);

CREATE INDEX IF NOT EXISTS idx_audit_log_occurred_at ON audit_log(occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_log_hotel_id ON audit_log(hotel_id);
CREATE INDEX IF NOT EXISTS idx_audit_log_actor_user_id ON audit_log(actor_user_id);

CREATE TABLE IF NOT EXISTS user_invitation (
    id BIGSERIAL PRIMARY KEY,
    hotel_id BIGINT NOT NULL REFERENCES hotels(id),
    email VARCHAR(254) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    role VARCHAR(50) NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    invited_by_user_id BIGINT REFERENCES users(id),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMP NOT NULL,
    accepted_at TIMESTAMP,
    revoked_at TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_user_invitation_hotel_id ON user_invitation(hotel_id);
CREATE INDEX IF NOT EXISTS idx_user_invitation_email ON user_invitation(email);
CREATE INDEX IF NOT EXISTS idx_user_invitation_expires_at ON user_invitation(expires_at);