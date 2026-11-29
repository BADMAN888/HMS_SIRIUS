CREATE INDEX IF NOT EXISTS idx_reservations_room_checkin_checkout
    ON reservations (room_id, check_in, check_out);
CREATE INDEX IF NOT EXISTS idx_reservations_status
    ON reservations (status);
CREATE INDEX IF NOT EXISTS idx_reservations_group_booking
    ON reservations (group_booking_id);
CREATE INDEX IF NOT EXISTS idx_reservations_primary_guest
    ON reservations (primary_guest_id);

CREATE INDEX IF NOT EXISTS idx_payments_folio
    ON payments (folio_id);
CREATE INDEX IF NOT EXISTS idx_payments_reversal_of
    ON payments (reversal_of_id);
CREATE INDEX IF NOT EXISTS idx_accruals_folio
    ON accruals (folio_id);
CREATE INDEX IF NOT EXISTS idx_accruals_reservation
    ON accruals (reservation_id);
CREATE INDEX IF NOT EXISTS idx_accruals_hotel
    ON accruals (hotel_id);

CREATE INDEX IF NOT EXISTS idx_folios_reservation
    ON folios (reservation_id);
CREATE INDEX IF NOT EXISTS idx_folios_hotel
    ON folios (hotel_id);

CREATE INDEX IF NOT EXISTS idx_balance_transactions_account_created
    ON balance_transactions (balance_account_id, created_at);
CREATE INDEX IF NOT EXISTS idx_balance_accounts_customer_hotel
    ON balance_accounts (customer_id, hotel_id);

CREATE INDEX IF NOT EXISTS idx_rooms_hotel
    ON rooms (hotel_id);
CREATE INDEX IF NOT EXISTS idx_rooms_category_status
    ON rooms (category_id, status);
CREATE INDEX IF NOT EXISTS idx_room_unavailabilities_room_start_end
    ON room_unavailabilities (room_id, start_at, end_at);

CREATE INDEX IF NOT EXISTS idx_profiles_hotel
    ON profiles (hotel_id);
CREATE INDEX IF NOT EXISTS idx_guest_documents_profile
    ON guest_documents (profile_id);
