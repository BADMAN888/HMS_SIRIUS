CREATE TABLE legal_entity_bank_accounts (
    id BIGSERIAL PRIMARY KEY,
    legal_entity_id BIGINT NOT NULL REFERENCES legal_entities(id),
    iban VARCHAR(34) NOT NULL,
    bank_name VARCHAR(255) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_legal_entity_bank_iban UNIQUE (legal_entity_id, iban)
);
