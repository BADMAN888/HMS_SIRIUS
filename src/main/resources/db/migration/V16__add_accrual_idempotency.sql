ALTER TABLE accruals
    ADD COLUMN idempotency_key varchar(64),
    ADD COLUMN idempotency_hash varchar(64);

CREATE INDEX idx_accruals_hotel_idempotency
    ON accruals (hotel_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
