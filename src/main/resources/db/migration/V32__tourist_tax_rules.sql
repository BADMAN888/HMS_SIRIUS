CREATE TABLE tourist_tax_rules (
    id BIGSERIAL PRIMARY KEY,
    hotel_id BIGINT NOT NULL REFERENCES hotels(id),
    tax_rate_id BIGINT NOT NULL REFERENCES tax_rates(id),
    tax_status VARCHAR(30) NOT NULL CHECK (tax_status IN ('RESIDENT', 'NON_RESIDENT')),
    quantity_basis VARCHAR(30) NOT NULL CHECK (quantity_basis IN ('ADULTS', 'GUESTS')),
    valid_from DATE NOT NULL,
    valid_to DATE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CHECK (valid_to IS NULL OR valid_to >= valid_from)
);
CREATE INDEX idx_tourist_tax_rules_hotel ON tourist_tax_rules(hotel_id, tax_status, valid_from);
