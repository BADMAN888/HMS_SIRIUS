ALTER TABLE group_bookings
    ADD COLUMN IF NOT EXISTS adults integer,
    ADD COLUMN IF NOT EXISTS children integer,
    ADD COLUMN IF NOT EXISTS manager_id bigint,
    ADD COLUMN IF NOT EXISTS source_company_id bigint,
    ADD COLUMN IF NOT EXISTS operator_company_id bigint,
    ADD COLUMN IF NOT EXISTS rate_id bigint;

ALTER TABLE group_bookings
    ADD CONSTRAINT fk_group_bookings_manager FOREIGN KEY (manager_id) REFERENCES users (id),
    ADD CONSTRAINT fk_group_bookings_source_company FOREIGN KEY (source_company_id) REFERENCES companies (id),
    ADD CONSTRAINT fk_group_bookings_operator_company FOREIGN KEY (operator_company_id) REFERENCES companies (id),
    ADD CONSTRAINT fk_group_bookings_rate FOREIGN KEY (rate_id) REFERENCES rates (id);
