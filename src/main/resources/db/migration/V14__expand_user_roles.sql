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

UPDATE users
SET role = 'RECEPTIONIST'
WHERE role = 'USER';

ALTER TABLE users
    ADD CONSTRAINT users_role_check
        CHECK (role IN ('ADMIN', 'HOTEL_ADMIN', 'RECEPTIONIST', 'HOUSEKEEPING'));
