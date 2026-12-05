-- SYSTEM_ADMIN трябва да получава всички права автоматично,
-- включително тези добавени в по-късни миграции (V7, V15, и т.н.)
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.name = 'SYSTEM_ADMIN'
ON CONFLICT DO NOTHING;
