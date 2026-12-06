CREATE TABLE IF NOT EXISTS user_permissions (
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    permission VARCHAR(80) NOT NULL,
    PRIMARY KEY (user_id, permission)
);

CREATE INDEX IF NOT EXISTS idx_user_permissions_user_id ON user_permissions(user_id);

INSERT INTO user_permissions (user_id, permission)
SELECT u.id, p.permission
FROM users u
CROSS JOIN (
    VALUES
        ('RESERVATIONS_VIEW'),
        ('RESERVATIONS_MANAGE'),
        ('GUESTS_VIEW'),
        ('GUESTS_MANAGE'),
        ('FINANCE_VIEW'),
        ('FINANCE_MANAGE'),
        ('HOUSEKEEPING_ACCESS'),
        ('REPORTS_VIEW'),
        ('PRICING_MANAGE'),
        ('HOTEL_SETTINGS_MANAGE'),
        ('USERS_MANAGE'),
        ('AUDIT_VIEW')
) AS p(permission)
WHERE u.role IN ('ADMIN', 'HOTEL_ADMIN')
ON CONFLICT DO NOTHING;

INSERT INTO user_permissions (user_id, permission)
SELECT u.id, p.permission
FROM users u
CROSS JOIN (
    VALUES
        ('RESERVATIONS_VIEW'),
        ('RESERVATIONS_MANAGE'),
        ('GUESTS_VIEW'),
        ('GUESTS_MANAGE'),
        ('FINANCE_VIEW'),
        ('FINANCE_MANAGE'),
        ('HOUSEKEEPING_ACCESS'),
        ('REPORTS_VIEW'),
        ('PRICING_MANAGE'),
        ('HOTEL_SETTINGS_MANAGE'),
        ('AUDIT_VIEW')
) AS p(permission)
WHERE u.role = 'MANAGER'
ON CONFLICT DO NOTHING;

INSERT INTO user_permissions (user_id, permission)
SELECT u.id, p.permission
FROM users u
CROSS JOIN (
    VALUES
        ('RESERVATIONS_VIEW'),
        ('GUESTS_VIEW'),
        ('FINANCE_VIEW'),
        ('FINANCE_MANAGE'),
        ('REPORTS_VIEW')
) AS p(permission)
WHERE u.role = 'ACCOUNTANT'
ON CONFLICT DO NOTHING;

INSERT INTO user_permissions (user_id, permission)
SELECT u.id, p.permission
FROM users u
CROSS JOIN (
    VALUES
        ('RESERVATIONS_VIEW'),
        ('RESERVATIONS_MANAGE'),
        ('GUESTS_VIEW'),
        ('GUESTS_MANAGE'),
        ('FINANCE_VIEW'),
        ('FINANCE_MANAGE'),
        ('HOUSEKEEPING_ACCESS')
) AS p(permission)
WHERE u.role = 'RECEPTIONIST'
ON CONFLICT DO NOTHING;

INSERT INTO user_permissions (user_id, permission)
SELECT u.id, 'HOUSEKEEPING_ACCESS'
FROM users u
WHERE u.role = 'HOUSEKEEPING'
ON CONFLICT DO NOTHING;

INSERT INTO user_permissions (user_id, permission)
SELECT u.id, p.permission
FROM users u
CROSS JOIN (
    VALUES
        ('RESERVATIONS_VIEW'),
        ('GUESTS_VIEW'),
        ('FINANCE_VIEW'),
        ('REPORTS_VIEW')
) AS p(permission)
WHERE u.role = 'VIEWER'
ON CONFLICT DO NOTHING;
