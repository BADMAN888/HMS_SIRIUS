ALTER TABLE folio_documents ADD COLUMN seller_id BIGINT REFERENCES legal_entities(id);

CREATE TABLE ledger_accounts (
    id BIGSERIAL PRIMARY KEY,
    legal_entity_id BIGINT NOT NULL REFERENCES legal_entities(id),
    code VARCHAR(30) NOT NULL,
    name VARCHAR(255) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_ledger_account_code UNIQUE (legal_entity_id, code)
);
CREATE TABLE ledger_settings (
    legal_entity_id BIGINT PRIMARY KEY REFERENCES legal_entities(id),
    receivable_account_id BIGINT NOT NULL REFERENCES ledger_accounts(id),
    revenue_account_id BIGINT NOT NULL REFERENCES ledger_accounts(id),
    tax_account_id BIGINT REFERENCES ledger_accounts(id),
    automatic_posting BOOLEAN NOT NULL DEFAULT FALSE,
    closed_through DATE
);
CREATE TABLE journal_entries (
    id BIGSERIAL PRIMARY KEY,
    hotel_id BIGINT NOT NULL REFERENCES hotels(id),
    legal_entity_id BIGINT NOT NULL REFERENCES legal_entities(id),
    entry_date DATE NOT NULL,
    description VARCHAR(500) NOT NULL,
    document_id BIGINT REFERENCES folio_documents(id),
    reversal_of_id BIGINT REFERENCES journal_entries(id),
    CONSTRAINT uk_journal_document UNIQUE (document_id),
    CONSTRAINT uk_journal_reversal UNIQUE (reversal_of_id)
);
CREATE INDEX idx_journal_hotel_date ON journal_entries(hotel_id, entry_date, id);
CREATE TABLE journal_lines (
    id BIGSERIAL PRIMARY KEY,
    entry_id BIGINT NOT NULL REFERENCES journal_entries(id),
    account_id BIGINT NOT NULL REFERENCES ledger_accounts(id),
    debit NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (debit >= 0),
    credit NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (credit >= 0),
    CHECK ((debit > 0 AND credit = 0) OR (credit > 0 AND debit = 0))
);
CREATE INDEX idx_journal_lines_entry ON journal_lines(entry_id);
