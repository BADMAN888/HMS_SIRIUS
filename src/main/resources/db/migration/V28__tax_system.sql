ALTER TABLE facilities DROP CONSTRAINT IF EXISTS facilities_tax_type_check;
ALTER TABLE facilities DROP COLUMN IF EXISTS tax_type;

ALTER TABLE legal_entities ADD COLUMN IF NOT EXISTS vat_payer BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE legal_entities ADD COLUMN IF NOT EXISTS excise_payer BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE tax_rates (
    id BIGSERIAL PRIMARY KEY,
    hotel_id BIGINT NOT NULL REFERENCES hotels(id),
    name VARCHAR(120) NOT NULL,
    tax_type VARCHAR(30) NOT NULL CHECK (tax_type IN ('VAT', 'EXCISE', 'TOURIST_TAX', 'OTHER')),
    calculation_method VARCHAR(30) NOT NULL CHECK (calculation_method IN ('PERCENTAGE', 'FIXED_PER_UNIT')),
    base_type VARCHAR(30) NOT NULL CHECK (base_type IN ('NET_PRICE', 'PRICE_WITH_VAT')),
    rate NUMERIC(12, 4) NOT NULL CHECK (rate >= 0),
    inclusive BOOLEAN NOT NULL DEFAULT TRUE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_tax_rates_hotel_active ON tax_rates(hotel_id, active);

CREATE TABLE facility_tax_rates (
    facility_id BIGINT NOT NULL REFERENCES facilities(id) ON DELETE CASCADE,
    tax_rate_id BIGINT NOT NULL REFERENCES tax_rates(id) ON DELETE CASCADE,
    PRIMARY KEY (facility_id, tax_rate_id)
);

CREATE INDEX idx_facility_tax_rates_tax_rate ON facility_tax_rates(tax_rate_id);

ALTER TABLE accruals ADD COLUMN IF NOT EXISTS net_amount NUMERIC(12, 2);
ALTER TABLE accruals ADD COLUMN IF NOT EXISTS tax_amount NUMERIC(12, 2);

UPDATE accruals
SET net_amount = amount,
    tax_amount = 0.00
WHERE net_amount IS NULL;

ALTER TABLE accruals ALTER COLUMN net_amount SET NOT NULL;
ALTER TABLE accruals ALTER COLUMN tax_amount SET NOT NULL;

CREATE TABLE accrual_taxes (
    id BIGSERIAL PRIMARY KEY,
    accrual_id BIGINT NOT NULL REFERENCES accruals(id) ON DELETE CASCADE,
    tax_rate_id BIGINT REFERENCES tax_rates(id) ON DELETE SET NULL,
    tax_name VARCHAR(120) NOT NULL,
    tax_type VARCHAR(30) NOT NULL CHECK (tax_type IN ('VAT', 'EXCISE', 'TOURIST_TAX', 'OTHER')),
    calculation_method VARCHAR(30) NOT NULL CHECK (calculation_method IN ('PERCENTAGE', 'FIXED_PER_UNIT')),
    rate NUMERIC(12, 4) NOT NULL,
    base_amount NUMERIC(12, 2) NOT NULL,
    tax_amount NUMERIC(12, 2) NOT NULL,
    inclusive BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX idx_accrual_taxes_accrual ON accrual_taxes(accrual_id);
