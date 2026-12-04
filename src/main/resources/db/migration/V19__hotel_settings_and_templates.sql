ALTER TABLE hotels
    ADD COLUMN IF NOT EXISTS early_check_in_fee_percent NUMERIC(5, 2) NOT NULL DEFAULT 50.00,
    ADD COLUMN IF NOT EXISTS late_check_out_fee_percent NUMERIC(5, 2) NOT NULL DEFAULT 50.00,
    ADD COLUMN IF NOT EXISTS child_free_max_age INTEGER NOT NULL DEFAULT 6,
    ADD COLUMN IF NOT EXISTS child_max_age INTEGER NOT NULL DEFAULT 14,
    ADD COLUMN IF NOT EXISTS vat_percent NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS tourist_tax_resident_rate NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS tourist_tax_non_resident_rate NUMERIC(10, 2) NOT NULL DEFAULT 0.00;

ALTER TABLE room_categories
    ADD COLUMN IF NOT EXISTS area_sqm NUMERIC(6, 2),
    ADD COLUMN IF NOT EXISTS max_adults INTEGER NOT NULL DEFAULT 2,
    ADD COLUMN IF NOT EXISTS max_children INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS bed_type VARCHAR(50),
    ADD COLUMN IF NOT EXISTS amenities VARCHAR(500);

ALTER TABLE rooms
    ADD COLUMN IF NOT EXISTS building VARCHAR(50);

CREATE TABLE IF NOT EXISTS hotel_document_templates (
    id BIGSERIAL PRIMARY KEY,
    hotel_id BIGINT NOT NULL REFERENCES hotels(id) ON DELETE CASCADE,
    template_key VARCHAR(50) NOT NULL,
    title VARCHAR(150) NOT NULL,
    subject VARCHAR(255),
    header_text TEXT,
    body_text TEXT,
    footer_text TEXT,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_hotel_doc_template UNIQUE (hotel_id, template_key)
);

CREATE INDEX IF NOT EXISTS idx_hotel_doc_templates_hotel ON hotel_document_templates (hotel_id);
