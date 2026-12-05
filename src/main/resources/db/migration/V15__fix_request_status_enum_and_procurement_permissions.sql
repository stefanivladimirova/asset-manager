-- V15__fix_request_status_enum_and_procurement_permissions.sql

-- -------------------------------------------------------
-- Part 1: Convert PostgreSQL enum types → VARCHAR(50)
-- Wrapped in DO blocks so re-running is safe if already done.
-- -------------------------------------------------------

DO $$
BEGIN
  IF EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'resource_requests' AND column_name = 'status'
      AND data_type = 'USER-DEFINED'
  ) THEN
    ALTER TABLE resource_requests ALTER COLUMN status DROP DEFAULT;
    ALTER TABLE resource_requests ALTER COLUMN status TYPE VARCHAR(50) USING status::TEXT;
    ALTER TABLE resource_requests ALTER COLUMN status SET DEFAULT 'SUBMITTED';
  END IF;
END$$;

DROP TYPE IF EXISTS request_status;

DO $$
BEGIN
  IF EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'purchase_orders' AND column_name = 'status'
      AND data_type = 'USER-DEFINED'
  ) THEN
    ALTER TABLE purchase_orders ALTER COLUMN status DROP DEFAULT;
    ALTER TABLE purchase_orders ALTER COLUMN status TYPE VARCHAR(50) USING status::TEXT;
    ALTER TABLE purchase_orders ALTER COLUMN status SET DEFAULT 'DRAFT';
  END IF;
END$$;

DROP TYPE IF EXISTS purchase_order_status;

-- -------------------------------------------------------
-- Part 2: Add missing fine-grained procurement & request
-- permissions. ON CONFLICT DO NOTHING makes this idempotent.
-- -------------------------------------------------------

INSERT INTO permissions (name, description)
VALUES
  ('SUPPLIER_VIEW',          'Преглед на доставчици'),
  ('SUPPLIER_MANAGE',        'Управление на доставчици'),
  ('OFFER_VIEW',             'Преглед на оферти'),
  ('OFFER_MANAGE',           'Управление на оферти'),
  ('ORDER_VIEW',             'Преглед на поръчки'),
  ('ORDER_CREATE',           'Създаване на поръчки'),
  ('ORDER_APPROVE_DEPT',     'Одобряване на поръчки (отдел)'),
  ('ORDER_APPROVE_FINANCE',  'Финансово одобряване на поръчки'),
  ('REQUEST_SUBMIT',         'Подаване на заявки за ресурси'),
  ('REQUEST_VIEW_ALL',       'Преглед на всички заявки'),
  ('REQUEST_APPROVE_DEPT',   'Одобряване на заявки (отдел)')
ON CONFLICT (name) DO NOTHING;

-- Grant new permissions to SYSTEM_ADMIN
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.name = 'SYSTEM_ADMIN'
  AND p.name IN (
    'SUPPLIER_VIEW', 'SUPPLIER_MANAGE',
    'OFFER_VIEW', 'OFFER_MANAGE',
    'ORDER_VIEW', 'ORDER_CREATE', 'ORDER_APPROVE_DEPT', 'ORDER_APPROVE_FINANCE',
    'REQUEST_SUBMIT', 'REQUEST_VIEW_ALL', 'REQUEST_APPROVE_DEPT'
  )
ON CONFLICT DO NOTHING;

-- Grant procurement permissions to PROCUREMENT_SPEC
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.name = 'PROCUREMENT_SPEC'
  AND p.name IN ('SUPPLIER_VIEW', 'SUPPLIER_MANAGE', 'OFFER_VIEW', 'OFFER_MANAGE',
                 'ORDER_VIEW', 'ORDER_CREATE')
ON CONFLICT DO NOTHING;

-- Grant finance permissions to FINANCIAL_MANAGER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.name = 'FINANCIAL_MANAGER'
  AND p.name IN ('SUPPLIER_VIEW', 'OFFER_VIEW', 'ORDER_VIEW', 'ORDER_APPROVE_FINANCE')
ON CONFLICT DO NOTHING;

-- Grant request submit to TEACHER, RESEARCHER, STUDENT
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.name IN ('TEACHER', 'RESEARCHER', 'STUDENT')
  AND p.name = 'REQUEST_SUBMIT'
ON CONFLICT DO NOTHING;

-- Grant request + order permissions to HEAD_OF_DEPT
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.name = 'HEAD_OF_DEPT'
  AND p.name IN ('REQUEST_SUBMIT', 'REQUEST_VIEW_ALL', 'REQUEST_APPROVE_DEPT', 'ORDER_APPROVE_DEPT',
                 'SUPPLIER_VIEW', 'OFFER_VIEW', 'ORDER_VIEW')
ON CONFLICT DO NOTHING;
