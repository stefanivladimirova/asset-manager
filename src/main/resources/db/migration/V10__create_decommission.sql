-- М11: Бракуване на сървъри
-- Съхранява одитния запис за бракуването — кой, кога, причина, какво стана с VM-ите.

CREATE TABLE decommission_records (
    id              BIGSERIAL PRIMARY KEY,
    server_id       UUID        NOT NULL REFERENCES physical_servers(id) ON DELETE CASCADE,
    reason          TEXT        NOT NULL,
    vm_disposition  VARCHAR(20) NOT NULL DEFAULT 'DELETED',  -- DELETED | MIGRATED
    target_server_id UUID       REFERENCES physical_servers(id) ON DELETE SET NULL,
    vms_affected    INTEGER     NOT NULL DEFAULT 0,
    decommissioned_by_id UUID   REFERENCES users(id) ON DELETE SET NULL,
    mfa_verified    BOOLEAN     NOT NULL DEFAULT TRUE,
    notes           TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- SERVER_DECOMMISSION вече е в V1, но го присвояваме и на SYSTEM_ADMIN ако го няма
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.name = 'SYSTEM_ADMIN'
  AND p.name = 'SERVER_DECOMMISSION'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp2
      WHERE rp2.role_id = r.id AND rp2.permission_id = p.id
  );
