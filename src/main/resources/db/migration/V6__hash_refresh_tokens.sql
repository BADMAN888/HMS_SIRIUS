DELETE FROM refresh_tokens;

ALTER TABLE refresh_tokens
    DROP COLUMN token,
    ADD COLUMN token_hash varchar(64) NOT NULL;

ALTER TABLE refresh_tokens
    ADD CONSTRAINT uk_refresh_tokens_token_hash UNIQUE (token_hash);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);
