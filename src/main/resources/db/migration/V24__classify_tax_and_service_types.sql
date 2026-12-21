ALTER TABLE facilities ADD COLUMN tax_type VARCHAR(30);
ALTER TABLE facilities DROP CONSTRAINT IF EXISTS facilities_type_check;
ALTER TABLE facilities ADD CONSTRAINT facilities_type_check CHECK (type IN (
    'STANDARD', 'ACCOMMODATION', 'TAX', 'SPA', 'PARKING', 'TRANSFER', 'LAUNDRY',
    'FOOD_BEVERAGE', 'MINIBAR', 'ROOM_SERVICE', 'RENTAL', 'ENTERTAINMENT', 'PETS',
    'BREAKFAST', 'EARLY_CHECK_IN', 'LATE_CHECK_OUT', 'TOURIST_TAX'
));
UPDATE facilities SET type = 'TAX', tax_type = 'TOURIST_TAX' WHERE type = 'TOURIST_TAX';
ALTER TABLE facilities ADD CONSTRAINT facilities_tax_type_check CHECK (
    (type = 'TAX' AND tax_type IS NOT NULL AND tax_type IN ('TOURIST_TAX', 'OTHER'))
    OR (type <> 'TAX' AND tax_type IS NULL)
);
