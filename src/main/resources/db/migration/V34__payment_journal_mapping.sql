ALTER TABLE ledger_settings
    ADD COLUMN automatic_payments BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN cash_account_id BIGINT REFERENCES ledger_accounts(id),
    ADD COLUMN card_account_id BIGINT REFERENCES ledger_accounts(id),
    ADD COLUMN bank_account_id BIGINT REFERENCES ledger_accounts(id),
    ADD COLUMN balance_account_id BIGINT REFERENCES ledger_accounts(id),
    ADD COLUMN advance_account_id BIGINT REFERENCES ledger_accounts(id);
ALTER TABLE journal_entries ADD COLUMN payment_id BIGINT REFERENCES payments(id);
ALTER TABLE journal_entries ADD CONSTRAINT uk_journal_payment UNIQUE (payment_id);
