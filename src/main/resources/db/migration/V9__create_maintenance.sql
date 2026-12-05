-- V9__create_maintenance.sql
-- М8 + М9: Поддръжка, ремонти, гаранции, надстройки

CREATE TABLE maintenance_windows (
    id                  BIGSERIAL    PRIMARY KEY,
    server_id           UUID         NOT NULL REFERENCES physical_servers(id) ON DELETE CASCADE,
    maintenance_type    VARCHAR(50)  NOT NULL,  -- PLANNED, EMERGENCY, UPGRADE, INSPECTION
    description         TEXT,
    scheduled_start     TIMESTAMPTZ  NOT NULL,
    scheduled_end       TIMESTAMPTZ,
    actual_start        TIMESTAMPTZ,
    actual_end          TIMESTAMPTZ,
    status              VARCHAR(20)  NOT NULL DEFAULT 'SCHEDULED',  -- SCHEDULED, IN_PROGRESS, COMPLETED, CANCELLED
    technician_id       UUID         REFERENCES users(id) ON DELETE SET NULL,
    external_ticket_ref VARCHAR(255),  -- ID в JIRA/ServiceNow/etc.
    findings            TEXT,          -- Описание на открити проблеми
    actions_taken       TEXT,          -- Извършени действия
    created_by_id       UUID         REFERENCES users(id) ON DELETE SET NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_maint_server ON maintenance_windows(server_id);
CREATE INDEX idx_maint_status ON maintenance_windows(status);
CREATE INDEX idx_maint_scheduled ON maintenance_windows(scheduled_start);

-- Нови права
INSERT INTO permissions (name, description) VALUES
    ('MAINTENANCE_VIEW', 'Преглед на планове за поддръжка и история'),
    ('HARDWARE_UPGRADE', 'Регистриране на хардуерни надстройки и ремонти')
ON CONFLICT (name) DO NOTHING;

-- WAREHOUSE и SYSTEM_ADMIN получават тези права
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name IN ('WAREHOUSE', 'SYSTEM_ADMIN')
  AND p.name IN ('MAINTENANCE_VIEW', 'MAINTENANCE_MANAGE', 'HARDWARE_UPGRADE')
ON CONFLICT DO NOTHING;

-- HEAD_OF_DEPT може да вижда
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'HEAD_OF_DEPT'
  AND p.name = 'MAINTENANCE_VIEW'
ON CONFLICT DO NOTHING;
