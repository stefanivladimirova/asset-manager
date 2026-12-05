-- V6__create_delivery_documents.sql
-- М4: Доставка и инсталация — документи към физически сървъри

CREATE TABLE delivery_documents (
    id              BIGSERIAL    PRIMARY KEY,
    server_id       UUID         NOT NULL REFERENCES physical_servers(id) ON DELETE CASCADE,
    doc_type        VARCHAR(50)  NOT NULL,  -- INVOICE, DELIVERY_NOTE, ACCEPTANCE_PROTOCOL, WARRANTY_CARD, OTHER
    file_url        VARCHAR(1000) NOT NULL,
    description     VARCHAR(500),
    uploaded_by_id  UUID         REFERENCES users(id) ON DELETE SET NULL,
    uploaded_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_delivery_docs_server ON delivery_documents(server_id);
CREATE INDEX idx_delivery_docs_type   ON delivery_documents(server_id, doc_type);

-- Нови права за доставка
INSERT INTO permissions (name, description) VALUES
    ('DELIVERY_MANAGE', 'Регистриране на доставки, инсталация и активация на сървъри'),
    ('ORDER_VIEW',      'Преглед на поръчки за покупка'),
    ('OFFER_MANAGE',    'Управление на оферти от доставчици'),
    ('SUPPLIER_MANAGE', 'Управление на доставчици'),
    ('ORDER_CREATE',    'Създаване на заявки за поръчка'),
    ('ORDER_APPROVE_DEPT',    'Одобряване на поръчки на ниво катедра'),
    ('ORDER_APPROVE_FINANCE', 'Финансово одобряване на поръчки')
ON CONFLICT (name) DO NOTHING;

-- SYSTEM_ADMIN получава новите права автоматично (вече е seed с "всичко")
-- Допълваме и WAREHOUSE с DELIVERY_MANAGE
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'WAREHOUSE'
  AND p.name IN ('DELIVERY_MANAGE')
ON CONFLICT DO NOTHING;

-- PROCUREMENT_SPEC
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'PROCUREMENT_SPEC'
  AND p.name IN ('ORDER_VIEW', 'OFFER_MANAGE', 'SUPPLIER_MANAGE',
                 'ORDER_CREATE', 'ORDER_APPROVE_DEPT', 'ORDER_VIEW')
ON CONFLICT DO NOTHING;

-- FINANCIAL_MANAGER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'FINANCIAL_MANAGER'
  AND p.name IN ('ORDER_VIEW', 'ORDER_APPROVE_FINANCE')
ON CONFLICT DO NOTHING;

-- HEAD_OF_DEPT
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'HEAD_OF_DEPT'
  AND p.name IN ('ORDER_VIEW', 'ORDER_APPROVE_DEPT')
ON CONFLICT DO NOTHING;
