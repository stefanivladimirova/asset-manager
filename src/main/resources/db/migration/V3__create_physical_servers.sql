-- V3__create_physical_servers.sql
-- Физически сървъри и свързаните таблици

CREATE TYPE server_status AS ENUM (
    'REQUESTED',
    'APPROVED',
    'ORDERED',
    'DELIVERED',
    'INSTALLED',
    'ACTIVE',
    'MAINTENANCE',
    'SUSPENDED',
    'DECOMMISSIONED'
);

CREATE TABLE physical_servers (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    -- Идентификация
    hostname                VARCHAR(255) NOT NULL UNIQUE,
    inventory_number        VARCHAR(100) UNIQUE,       -- генериран при доставка
    accounting_number       VARCHAR(100),
    serial_number           VARCHAR(255),
    -- Статус (State Machine)
    status                  server_status NOT NULL DEFAULT 'REQUESTED',
    -- Технически характеристики
    manufacturer            VARCHAR(100),
    model                   VARCHAR(255),
    cpu_specs               VARCHAR(500),
    ram_gb                  INTEGER,
    disk_specs              VARCHAR(500),
    gpu_specs               VARCHAR(500),
    psu_specs               VARCHAR(255),
    os_hypervisor           VARCHAR(255),
    -- Местоположение
    location_address        VARCHAR(500),
    location_building       VARCHAR(255),
    location_room           VARCHAR(100),
    rack_name               VARCHAR(50),
    rack_unit               VARCHAR(20),
    -- Мрежа
    internal_ip             INET,
    public_ip               INET,
    ipmi_ip                 INET,
    -- Финанси
    purchase_date           DATE,
    warranty_expiry_date    DATE,
    purchase_price_excl_vat NUMERIC(12, 2),
    useful_life_years       INTEGER DEFAULT 5,
    monthly_power_cost      NUMERIC(8, 2),
    supplier_name           VARCHAR(255),
    -- Документи (URL-ове)
    invoice_url             VARCHAR(1000),
    warranty_card_url       VARCHAR(1000),
    remote_console_url      VARCHAR(1000),
    monitoring_url          VARCHAR(1000),
    datasheet_url           VARCHAR(1000),
    -- Отговорно лице
    owner_id                UUID REFERENCES users(id) ON DELETE SET NULL,
    -- Мета
    notes                   TEXT,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- История на хардуерните промени (Event Sourcing lite — М9)
CREATE TABLE server_hardware_history (
    id                  BIGSERIAL PRIMARY KEY,
    server_id           UUID         NOT NULL REFERENCES physical_servers(id) ON DELETE CASCADE,
    change_type         VARCHAR(50)  NOT NULL,  -- INITIAL, UPGRADE, REPAIR, COMPONENT_REPLACED
    component           VARCHAR(100) NOT NULL,  -- RAM, DISK, CPU, GPU, PSU
    old_value           VARCHAR(500),
    new_value           VARCHAR(500),
    cost                NUMERIC(10, 2),
    performed_by_id     UUID         REFERENCES users(id) ON DELETE SET NULL,
    performed_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    notes               TEXT
);

-- Преходи на State Machine (одит)
CREATE TABLE server_status_transitions (
    id                      BIGSERIAL    PRIMARY KEY,
    server_id               UUID         NOT NULL REFERENCES physical_servers(id) ON DELETE CASCADE,
    from_status             server_status,
    to_status               server_status NOT NULL,
    trigger_event           VARCHAR(100) NOT NULL,
    triggered_by_id         UUID         REFERENCES users(id) ON DELETE SET NULL,
    mfa_verified            BOOLEAN      NOT NULL DEFAULT FALSE,
    notes                   TEXT,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- Индекси
CREATE INDEX idx_servers_status   ON physical_servers(status);
CREATE INDEX idx_servers_hostname ON physical_servers(hostname);
CREATE INDEX idx_hw_history_server ON server_hardware_history(server_id);
CREATE INDEX idx_transitions_server ON server_status_transitions(server_id);
