CREATE TABLE folio_document_taxes (
    document_id BIGINT NOT NULL REFERENCES folio_documents(id),
    tax_index INTEGER NOT NULL,
    line_index INTEGER NOT NULL,
    tax_name VARCHAR(120) NOT NULL,
    tax_type VARCHAR(30) NOT NULL,
    calculation_method VARCHAR(30) NOT NULL,
    rate NUMERIC(12,4) NOT NULL,
    base_amount NUMERIC(12,2) NOT NULL,
    tax_amount NUMERIC(12,2) NOT NULL,
    PRIMARY KEY (document_id, tax_index)
);
CREATE TABLE tax_invoice_drafts (
    id BIGSERIAL PRIMARY KEY,
    document_id BIGINT NOT NULL UNIQUE REFERENCES folio_documents(id),
    seller_id BIGINT NOT NULL REFERENCES legal_entities(id),
    invoice_number VARCHAR(30) NOT NULL,
    event_date DATE NOT NULL,
    event_year INTEGER NOT NULL,
    seller_vat_id VARCHAR(20) NOT NULL,
    buyer_vat_id VARCHAR(20),
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT uk_tax_invoice_draft_number UNIQUE (seller_id, event_year, invoice_number)
);
CREATE TABLE tax_invoice_draft_codes (
    draft_id BIGINT NOT NULL REFERENCES tax_invoice_drafts(id),
    line_index INTEGER NOT NULL,
    classification_code VARCHAR(30) NOT NULL,
    PRIMARY KEY (draft_id, line_index)
);
