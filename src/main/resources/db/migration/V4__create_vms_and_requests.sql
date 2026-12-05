-- V4__create_vms_and_requests.sql
-- Виртуални машини, контейнери и заявки за ресурси

CREATE TYPE vm_type AS ENUM ('VM', 'DOCKER_CONTAINER');
CREATE TYPE vm_status AS ENUM ('CREATING', 'ACTIVE', 'SUSPENDED', 'DELETED');

CREATE TABLE virtual_machines (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    physical_server_id  UUID         NOT NULL REFERENCES physical_servers(id) ON DELETE RESTRICT,
    name                VARCHAR(255) NOT NULL,
    type                vm_type      NOT NULL,
    status              vm_status    NOT NULL DEFAULT 'CREATING',
    -- Ресурси (М7: AWS-подобни единици)
    vcpu_count          NUMERIC(5,2) NOT NULL,   -- поддържа дробни стойности (0.5, 1, 2...)
    ram_gb              NUMERIC(8,2) NOT NULL,
    disk_gb             NUMERIC(10,2) NOT NULL,
    vgpu_count          NUMERIC(5,2),            -- само за GPU сървъри
    -- Собственик и период
    assigned_user_id    UUID         REFERENCES users(id) ON DELETE SET NULL,
    assigned_project    VARCHAR(255),
    period_start        DATE,
    period_end          DATE,
    -- ОС / образ
    os_image            VARCHAR(255),
    -- Мета
    notes               TEXT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- Заявки за нов ресурс (М1)
CREATE TYPE request_status AS ENUM (
    'SUBMITTED', 'REVIEWING', 'APPROVED', 'REJECTED', 'ORDERED'
);

CREATE TABLE resource_requests (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    requester_id         UUID         NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    department           VARCHAR(255),
    purpose              TEXT         NOT NULL,
    -- Технически изисквания
    required_cpu         INTEGER,
    required_ram_gb      INTEGER,
    required_disk_gb     INTEGER,
    expected_users       INTEGER,
    priority             VARCHAR(20),
    justification        TEXT,
    -- Период
    period_start         DATE,
    period_end           DATE,
    -- Статус
    status               request_status NOT NULL DEFAULT 'SUBMITTED',
    -- Machine-readable export (М1 — МП корекция)
    content_hash         VARCHAR(64),   -- SHA-256 на съдържанието
    -- История на одобренията (JSONB масив с approver, action, reason, timestamp)
    approval_history     JSONB          NOT NULL DEFAULT '[]',
    -- Мета
    created_at           TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

-- Индекси
CREATE INDEX idx_vms_server     ON virtual_machines(physical_server_id);
CREATE INDEX idx_vms_user       ON virtual_machines(assigned_user_id);
CREATE INDEX idx_vms_status     ON virtual_machines(status);
CREATE INDEX idx_requests_user  ON resource_requests(requester_id);
CREATE INDEX idx_requests_status ON resource_requests(status);
