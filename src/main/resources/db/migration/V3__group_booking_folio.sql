ALTER TABLE folios
    ADD COLUMN IF NOT EXISTS group_booking_id bigint;

ALTER TABLE folios
    ADD CONSTRAINT fk_folios_group_booking FOREIGN KEY (group_booking_id) REFERENCES group_bookings (id);
