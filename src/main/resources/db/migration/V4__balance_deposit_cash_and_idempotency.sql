ALTER TABLE balance_transactions
    ADD COLUMN idempotency_key varchar(64);

ALTER TABLE balance_transactions
    ADD CONSTRAINT uk_balance_transactions_idempotency_key UNIQUE (idempotency_key);

ALTER TABLE cash_operations
    DROP CONSTRAINT cash_operations_operation_type_check;

ALTER TABLE cash_operations
    ADD CONSTRAINT ck_cash_operations_operation_type
        CHECK (operation_type IN ('PAYMENT', 'REFUND', 'SERVICE_IN', 'SERVICE_OUT', 'BALANCE_DEPOSIT'));
