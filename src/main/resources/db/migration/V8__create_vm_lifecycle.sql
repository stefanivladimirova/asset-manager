-- V8__create_vm_lifecycle.sql
-- М7: Жизнен цикъл на VM/контейнери

-- История на преходите на VM статус
CREATE TABLE vm_status_transitions (
    id              BIGSERIAL    PRIMARY KEY,
    vm_id           UUID         NOT NULL REFERENCES virtual_machines(id) ON DELETE CASCADE,
    from_status     vm_status,
    to_status       vm_status    NOT NULL,
    trigger_reason  VARCHAR(100) NOT NULL,  -- START, STOP, SUSPEND, RESUME, DELETE, MAINTENANCE_SUSPEND
    triggered_by_id UUID         REFERENCES users(id) ON DELETE SET NULL,
    notes           TEXT,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_vm_transitions_vm ON vm_status_transitions(vm_id);

-- Конфигурация на Docker контейнери
CREATE TABLE container_configs (
    id              BIGSERIAL    PRIMARY KEY,
    vm_id           UUID         NOT NULL UNIQUE REFERENCES virtual_machines(id) ON DELETE CASCADE,
    image_name      VARCHAR(500) NOT NULL,
    image_tag       VARCHAR(100) NOT NULL DEFAULT 'latest',
    port_mappings   JSONB        NOT NULL DEFAULT '[]',  -- [{hostPort, containerPort, protocol}]
    env_vars        JSONB        NOT NULL DEFAULT '{}',  -- {KEY: value}
    volumes         JSONB        NOT NULL DEFAULT '[]',  -- [{hostPath, containerPath, readOnly}]
    restart_policy  VARCHAR(50)  NOT NULL DEFAULT 'unless-stopped',
    network_mode    VARCHAR(100),
    resource_limits JSONB,                               -- {cpuShares, memoryMb, ...}
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- Симулирани метрики за VM (М6 Monitoring — данните се генерират при поискване)
CREATE TABLE vm_metrics_snapshots (
    id              BIGSERIAL    PRIMARY KEY,
    vm_id           UUID         NOT NULL REFERENCES virtual_machines(id) ON DELETE CASCADE,
    cpu_usage_pct   NUMERIC(5,2),
    ram_usage_pct   NUMERIC(5,2),
    disk_usage_pct  NUMERIC(5,2),
    network_rx_mb   NUMERIC(10,2),
    network_tx_mb   NUMERIC(10,2),
    recorded_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_vm_metrics_vm ON vm_metrics_snapshots(vm_id, recorded_at DESC);

-- Нови права за VM lifecycle
INSERT INTO permissions (name, description) VALUES
    ('VM_LIFECYCLE',   'Управление на жизнения цикъл на VM (start/stop/suspend)'),
    ('VM_METRICS_VIEW','Преглед на метрики на VM')
ON CONFLICT (name) DO NOTHING;

-- WAREHOUSE получава VM_LIFECYCLE
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name IN ('WAREHOUSE', 'SYSTEM_ADMIN')
  AND p.name IN ('VM_LIFECYCLE', 'VM_METRICS_VIEW')
ON CONFLICT DO NOTHING;
