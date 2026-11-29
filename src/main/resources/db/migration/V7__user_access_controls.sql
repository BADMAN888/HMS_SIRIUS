ALTER TABLE users
    ADD COLUMN enabled boolean NOT NULL DEFAULT true,
    ADD COLUMN password_changed_at timestamp with time zone;
