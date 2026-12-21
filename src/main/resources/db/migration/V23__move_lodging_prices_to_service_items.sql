ALTER TABLE price_lists ALTER COLUMN base_price DROP NOT NULL;
ALTER TABLE price_lists ALTER COLUMN base_price DROP DEFAULT;

ALTER TABLE facilities DROP CONSTRAINT IF EXISTS facilities_type_check;
ALTER TABLE facilities ADD CONSTRAINT facilities_type_check
    CHECK (type IN ('STANDARD', 'ACCOMMODATION', 'TOURIST_TAX', 'BREAKFAST', 'EARLY_CHECK_IN', 'LATE_CHECK_OUT'));

-- Move the old nightly price to the accommodation service. If a list already
-- contains a different price for that service, preserve both prices in a copy.
DO $$
DECLARE
    entry RECORD;
    target_id BIGINT;
    existing_price NUMERIC(12, 2);
    copy_name VARCHAR(100);
    suffix INTEGER;
BEGIN
    FOR entry IN
        SELECT a.id AS assignment_id, p.id AS list_id, p.hotel_id, p.name, p.description,
               p.currency, p.base_price, p.active, c.facility_id
        FROM rate_price_lists a
        JOIN price_lists p ON p.id = a.price_list_id
        JOIN service_components c ON c.rate_id = a.rate_id AND c.price_source = 'RATE_PRICE' AND c.active = true
        JOIN facilities f ON f.id = c.facility_id AND f.type = 'STANDARD'
        WHERE p.base_price IS NOT NULL
        ORDER BY a.id, c.id
    LOOP
        target_id := entry.list_id;
        SELECT price INTO existing_price FROM price_list_items
            WHERE price_list_id = target_id AND facility_id = entry.facility_id;
        IF FOUND AND existing_price <> entry.base_price THEN
            suffix := 0;
            LOOP
                copy_name := 'Перенесено ' || entry.list_id || '-' || entry.assignment_id || '-' || suffix;
                EXIT WHEN NOT EXISTS (SELECT 1 FROM price_lists WHERE hotel_id = entry.hotel_id AND name = copy_name);
                suffix := suffix + 1;
            END LOOP;
            INSERT INTO price_lists (hotel_id, name, description, currency, base_price, active)
                VALUES (entry.hotel_id, copy_name, entry.description, entry.currency, NULL, entry.active)
                RETURNING id INTO target_id;
            INSERT INTO price_list_items (price_list_id, facility_id, price)
                SELECT target_id, facility_id, price FROM price_list_items WHERE price_list_id = entry.list_id;
            UPDATE rate_price_lists SET price_list_id = target_id WHERE id = entry.assignment_id;
        END IF;
        INSERT INTO price_list_items (price_list_id, facility_id, price)
            VALUES (target_id, entry.facility_id, entry.base_price)
            ON CONFLICT (price_list_id, facility_id) DO UPDATE SET price = EXCLUDED.price;
    END LOOP;

    UPDATE facilities SET type = 'ACCOMMODATION'
    WHERE type = 'STANDARD' AND id IN (SELECT facility_id FROM service_components WHERE price_source = 'RATE_PRICE' AND active = true);

    UPDATE service_components SET price_source = 'FACILITY_PRICE'
    WHERE price_source = 'RATE_PRICE' AND active = true AND facility_id IN
        (SELECT id FROM facilities WHERE type = 'ACCOMMODATION');
END $$;
