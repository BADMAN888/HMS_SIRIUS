CREATE EXTENSION IF NOT EXISTS btree_gist;

ALTER TABLE reservations
    ADD CONSTRAINT ex_reservation_no_overlap
    EXCLUDE USING gist (
        room_id WITH =,
        tsrange(check_in, check_out, '[)') WITH &&
    )
    WHERE (status IN ('RESERVED', 'IN_HOUSE'))
    DEFERRABLE INITIALLY DEFERRED;
