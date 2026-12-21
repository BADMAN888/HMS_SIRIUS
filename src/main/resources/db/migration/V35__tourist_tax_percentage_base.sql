ALTER TABLE tourist_tax_rules ADD COLUMN base_amount NUMERIC(12,2);
ALTER TABLE tourist_tax_rules ADD CONSTRAINT ck_tourist_tax_base_positive CHECK (base_amount IS NULL OR base_amount > 0);
