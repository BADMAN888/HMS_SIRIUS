CREATE TABLE IF NOT EXISTS price_lists (
    id BIGSERIAL PRIMARY KEY,
    hotel_id BIGINT NOT NULL REFERENCES hotels(id),
    name VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    currency VARCHAR(3) NOT NULL DEFAULT 'UAH',
    base_price NUMERIC(12, 2) NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_price_list_hotel_name UNIQUE (hotel_id, name)
);

ALTER TABLE price_lists
    ADD COLUMN IF NOT EXISTS hotel_id BIGINT REFERENCES hotels(id),
    ADD COLUMN IF NOT EXISTS name VARCHAR(100),
    ADD COLUMN IF NOT EXISTS description VARCHAR(500),
    ADD COLUMN IF NOT EXISTS currency VARCHAR(3) NOT NULL DEFAULT 'UAH',
    ADD COLUMN IF NOT EXISTS base_price NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS active BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE IF NOT EXISTS price_list_items (
    id BIGSERIAL PRIMARY KEY,
    price_list_id BIGINT NOT NULL REFERENCES price_lists(id) ON DELETE CASCADE,
    facility_id BIGINT NOT NULL REFERENCES facilities(id),
    price NUMERIC(12, 2) NOT NULL,
    CONSTRAINT uk_price_list_item_facility UNIQUE (price_list_id, facility_id)
);

CREATE TABLE IF NOT EXISTS rate_price_lists (
    id BIGSERIAL PRIMARY KEY,
    rate_id BIGINT NOT NULL REFERENCES rates(id) ON DELETE CASCADE,
    price_list_id BIGINT NOT NULL REFERENCES price_lists(id),
    valid_from DATE NOT NULL,
    valid_to DATE
);

CREATE INDEX IF NOT EXISTS idx_price_lists_hotel_active ON price_lists (hotel_id, active);
CREATE INDEX IF NOT EXISTS idx_price_list_items_list ON price_list_items (price_list_id);
CREATE INDEX IF NOT EXISTS idx_rate_price_lists_rate_period ON rate_price_lists (rate_id, valid_from, valid_to);
