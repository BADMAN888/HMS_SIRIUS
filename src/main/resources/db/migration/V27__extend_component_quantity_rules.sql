ALTER TABLE service_components DROP CONSTRAINT IF EXISTS service_components_quantity_basis_check;
ALTER TABLE service_components ADD CONSTRAINT service_components_quantity_basis_check CHECK (
    quantity_basis IN ('FIXED', 'PER_STAY', 'PER_GUEST', 'PER_NIGHT', 'PER_GUEST_PER_NIGHT', 'PARENT_MULTIPLIER',
    'ROOM_NIGHTS', 'GUESTS', 'GUEST_NIGHTS', 'ADULTS', 'CHILDREN', 'ADULT_NIGHTS', 'CHILD_NIGHTS')
);
ALTER TABLE accruals DROP CONSTRAINT IF EXISTS accruals_component_quantity_basis_check;
ALTER TABLE accruals ADD CONSTRAINT accruals_component_quantity_basis_check CHECK (
    component_quantity_basis IN ('FIXED', 'PER_STAY', 'PER_GUEST', 'PER_NIGHT', 'PER_GUEST_PER_NIGHT', 'PARENT_MULTIPLIER',
    'ROOM_NIGHTS', 'GUESTS', 'GUEST_NIGHTS', 'ADULTS', 'CHILDREN', 'ADULT_NIGHTS', 'CHILD_NIGHTS')
);
