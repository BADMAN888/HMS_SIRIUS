CREATE TABLE folio_documents (
    id BIGSERIAL PRIMARY KEY,
    hotel_id BIGINT NOT NULL REFERENCES hotels(id),
    folio_id BIGINT NOT NULL REFERENCES folios(id),
    seller_name VARCHAR(500) NOT NULL,
    seller_edrpou VARCHAR(8) NOT NULL,
    bank_details VARCHAR(500),
    buyer_name VARCHAR(500) NOT NULL,
    buyer_identifier VARCHAR(100),
    issued_at TIMESTAMP NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('ISSUED', 'VOID')),
    void_reason VARCHAR(500),
    total_amount NUMERIC(12,2) NOT NULL,
    net_amount NUMERIC(12,2) NOT NULL,
    tax_amount NUMERIC(12,2) NOT NULL
);
CREATE UNIQUE INDEX uk_folio_document_issued ON folio_documents(folio_id) WHERE status = 'ISSUED';
CREATE INDEX idx_folio_documents_hotel ON folio_documents(hotel_id, id);

CREATE TABLE folio_document_lines (
    document_id BIGINT NOT NULL REFERENCES folio_documents(id),
    line_index INTEGER NOT NULL,
    name VARCHAR(255) NOT NULL,
    service_date DATE NOT NULL,
    quantity NUMERIC(10,3) NOT NULL,
    unit_price NUMERIC(12,2) NOT NULL,
    net_amount NUMERIC(12,2) NOT NULL,
    tax_amount NUMERIC(12,2) NOT NULL,
    amount NUMERIC(12,2) NOT NULL,
    PRIMARY KEY (document_id, line_index)
);
