-- V5__create_procurement.sql
-- Доставчици, оферти и заявки за покупка (М2–М3)

CREATE TYPE purchase_order_status AS ENUM (
    'DRAFT',
    'PENDING_DEPT_APPROVAL',
    'DEPT_APPROVED',
    'PENDING_FINANCE_APPROVAL',
    'FINANCE_APPROVED',
    'REJECTED',
    'ORDERED'
);

-- Доставчици
CREATE TABLE suppliers (
    id           BIGSERIAL    PRIMARY KEY,
    name         VARCHAR(255) NOT NULL UNIQUE,
    contact_name VARCHAR(255),
    email        VARCHAR(255),
    phone        VARCHAR(50),
    address      TEXT,
    website      VARCHAR(500),
    notes        TEXT,
    is_active    BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- Оферти (М2) — поддържат стъпкова доставка (МП)
CREATE TABLE procurement_offers (
    id               BIGSERIAL    PRIMARY KEY,
    resource_request_id UUID       REFERENCES resource_requests(id) ON DELETE SET NULL,
    supplier_id      BIGINT       NOT NULL REFERENCES suppliers(id) ON DELETE RESTRICT,
    product_name     VARCHAR(500) NOT NULL,
    manufacturer     VARCHAR(255),
    model            VARCHAR(255),
    -- Технически характеристики на офертата
    specs            TEXT,
    -- Цени
    unit_price_excl_vat NUMERIC(12,2) NOT NULL,
    vat_rate            NUMERIC(5,2)  NOT NULL DEFAULT 20.00,
    -- Стъпкова доставка (МП изискване)
    delivery_phase   INTEGER      NOT NULL DEFAULT 1,  -- Фаза 1, 2, 3...
    phase_description VARCHAR(500),                     -- "Шаси + PSU + дъно"
    -- Валидност на офертата (МП: 14-30 дни)
    offer_valid_until DATE,
    offer_pdf_url    VARCHAR(1000),
    product_url      VARCHAR(1000),
    is_preferred     BOOLEAN      NOT NULL DEFAULT FALSE,
    notes            TEXT,
    created_by       UUID         REFERENCES users(id) ON DELETE SET NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- Заявки за покупка / Доклади (М3)
CREATE TABLE purchase_orders (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    resource_request_id  UUID         REFERENCES resource_requests(id) ON DELETE SET NULL,
    -- Избрана оферта
    selected_offer_id    BIGINT       REFERENCES procurement_offers(id) ON DELETE SET NULL,
    -- Статус на одобрение
    status               purchase_order_status NOT NULL DEFAULT 'DRAFT',
    -- Мотиви за избора
    selection_rationale  TEXT,
    -- Очакван срок за доставка
    expected_delivery_date DATE,
    -- Финансова информация
    total_price_excl_vat NUMERIC(12,2),
    budget_line          VARCHAR(255),
    -- История на одобренията (JSONB)
    approval_history     JSONB        NOT NULL DEFAULT '[]',
    -- PDF доклад
    report_pdf_url       VARCHAR(1000),
    -- Финален номер на поръчката
    order_reference      VARCHAR(100),
    notes                TEXT,
    created_by           UUID         REFERENCES users(id) ON DELETE SET NULL,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- Индекси
CREATE INDEX idx_offers_request  ON procurement_offers(resource_request_id);
CREATE INDEX idx_offers_supplier ON procurement_offers(supplier_id);
CREATE INDEX idx_orders_request  ON purchase_orders(resource_request_id);
CREATE INDEX idx_orders_status   ON purchase_orders(status);

-- Seed: примерни доставчици
INSERT INTO suppliers (name, contact_name, email, website) VALUES
    ('Dell Technologies Bulgaria', 'Иван Петров', 'sales@dell.bg', 'https://dell.com'),
    ('HP Enterprise Bulgaria',     'Мария Иванова', 'hpe@hp.bg',   'https://hpe.com'),
    ('Lenovo Bulgaria',            'Георги Димитров', 'b2b@lenovo.bg', 'https://lenovo.com');
