-- V7__create_quotas_and_allocation.sql
-- М5: Квоти за ресурси и достъп до VM

-- Квоти за ресурси по потребител/проект
CREATE TABLE resource_quotas (
    id              BIGSERIAL   PRIMARY KEY,
    -- Може да е по потребител ИЛИ по проект, но не и двете
    user_id         UUID        REFERENCES users(id) ON DELETE CASCADE,
    project_name    VARCHAR(255),
    -- Лимити (NULL = неограничен)
    max_vcpu        NUMERIC(8, 2),
    max_ram_gb      NUMERIC(10, 2),
    max_disk_gb     NUMERIC(12, 2),
    max_vgpu        NUMERIC(6, 2),
    -- Мета
    notes           TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    -- Уникалност: един запис на потребител или на проект
    CONSTRAINT quota_target_check CHECK (
        (user_id IS NOT NULL AND project_name IS NULL) OR
        (user_id IS NULL AND project_name IS NOT NULL)
    )
);

CREATE UNIQUE INDEX idx_quota_user    ON resource_quotas(user_id) WHERE user_id IS NOT NULL;
CREATE UNIQUE INDEX idx_quota_project ON resource_quotas(project_name) WHERE project_name IS NOT NULL;

-- Права за достъп до VM
CREATE TABLE vm_access_grants (
    id          BIGSERIAL   PRIMARY KEY,
    vm_id       UUID        NOT NULL REFERENCES virtual_machines(id) ON DELETE CASCADE,
    user_id     UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    access_role VARCHAR(20) NOT NULL DEFAULT 'VIEWER',  -- OWNER, OPERATOR, VIEWER
    granted_by  UUID        REFERENCES users(id) ON DELETE SET NULL,
    granted_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (vm_id, user_id)
);

CREATE INDEX idx_vmaccess_vm   ON vm_access_grants(vm_id);
CREATE INDEX idx_vmaccess_user ON vm_access_grants(user_id);

-- Добавяме FK от virtual_machines към resource_requests (разрешената заявка)
ALTER TABLE virtual_machines
    ADD COLUMN resource_request_id UUID REFERENCES resource_requests(id) ON DELETE SET NULL;

CREATE INDEX idx_vms_request ON virtual_machines(resource_request_id);

-- Нови права
INSERT INTO permissions (name, description) VALUES
    ('VM_CREATE',         'Създаване на виртуална машина / контейнер'),
    ('VM_EDIT',           'Редактиране на параметрите на VM'),
    ('VM_DELETE',         'Изтриване / деактивиране на VM'),
    ('VM_ACCESS_MANAGE',  'Управление на права за достъп до VM'),
    ('QUOTA_VIEW',        'Преглед на квоти'),
    ('QUOTA_MANAGE',      'Създаване и редактиране на квоти')
ON CONFLICT (name) DO NOTHING;

-- SYSTEM_ADMIN вече ги получава (вярно за seed "всичко")
-- IT_ADMIN / WAREHOUSE получават VM права
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'WAREHOUSE'
  AND p.name IN ('VM_CREATE', 'VM_EDIT', 'VM_DELETE', 'VM_ACCESS_MANAGE',
                 'QUOTA_VIEW', 'QUOTA_MANAGE')
ON CONFLICT DO NOTHING;
