DO $$
DECLARE
    status_check_name text;
BEGIN
    SELECT con.conname
    INTO status_check_name
    FROM pg_constraint con
    JOIN pg_class rel ON rel.oid = con.conrelid
    JOIN pg_namespace nsp ON nsp.oid = rel.relnamespace
    WHERE nsp.nspname = current_schema()
      AND rel.relname = 'rooms'
      AND con.contype = 'c'
      AND pg_get_constraintdef(con.oid) LIKE '%status%';

    IF status_check_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE rooms DROP CONSTRAINT %I', status_check_name);
    END IF;
END $$;

UPDATE rooms
SET status = 'INSPECTED'
WHERE status = 'AVAILABLE';

UPDATE rooms
SET status = 'PENDING'
WHERE status = 'CLEANING';

ALTER TABLE rooms
    ADD CONSTRAINT rooms_status_check
        CHECK (status IN ('INSPECTED', 'OCCUPIED', 'PENDING', 'DIRTY'));
