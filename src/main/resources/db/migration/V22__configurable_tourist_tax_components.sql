ALTER TABLE service_components DROP CONSTRAINT IF EXISTS service_components_price_source_check;
ALTER TABLE service_components ADD CONSTRAINT service_components_price_source_check
    CHECK (price_source IN ('RATE_PRICE', 'FACILITY_PRICE', 'LEGACY_FACILITY_PRICE', 'NONE'));

ALTER TABLE accruals DROP CONSTRAINT IF EXISTS accruals_component_price_source_check;
ALTER TABLE accruals ADD CONSTRAINT accruals_component_price_source_check
    CHECK (component_price_source IN ('RATE_PRICE', 'FACILITY_PRICE', 'LEGACY_FACILITY_PRICE', 'NONE'));

-- Preserve the previous automatic tax for existing rates as editable components.
-- Legacy prices remain date based until the hotel moves them into price lists.
INSERT INTO service_components
    (active, included, multiplier, sort_order, facility_id, rate_id, price_source, quantity_basis)
SELECT true, false, 1, COALESCE((SELECT MAX(c.sort_order) FROM service_components c WHERE c.rate_id = r.id), 0) + 1,
       f.id, r.id, 'LEGACY_FACILITY_PRICE', 'PER_GUEST_PER_NIGHT'
FROM rates r
JOIN room_categories rc ON rc.id = r.category_id
JOIN (SELECT DISTINCT ON (hotel_id, tax_status) id, hotel_id, tax_status
      FROM facilities WHERE type = 'TOURIST_TAX' AND active = true
        AND tax_status IN ('RESIDENT', 'NON_RESIDENT')
      ORDER BY hotel_id, tax_status, id) f ON f.hotel_id = rc.hotel_id
WHERE NOT EXISTS (SELECT 1 FROM service_components c WHERE c.rate_id = r.id AND c.facility_id = f.id AND c.active = true);
