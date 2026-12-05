-- V2__create_audit_log.sql
-- Одит журнал за всички действия в системата

CREATE TABLE audit_log (
    id               BIGSERIAL    PRIMARY KEY,
    entity_type      VARCHAR(50)  NOT NULL,  -- SERVER, VM, USER, REQUEST, ...
    entity_id        VARCHAR(255),           -- UUID или друг идентификатор
    action           VARCHAR(100) NOT NULL,  -- CREATE, UPDATE, STATUS_CHANGE, LOGIN_SUCCESS, ...
    performed_by     UUID         REFERENCES users(id) ON DELETE SET NULL,
    performed_by_username VARCHAR(50),       -- denormalized за история
    ip_address       INET,
    old_value        JSONB,
    new_value        JSONB,
    mfa_verified     BOOLEAN      NOT NULL DEFAULT FALSE,
    description      TEXT,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- Индекси за честите заявки в одит view-то
CREATE INDEX idx_audit_entity        ON audit_log(entity_type, entity_id);
CREATE INDEX idx_audit_performed_by  ON audit_log(performed_by);
CREATE INDEX idx_audit_created_at    ON audit_log(created_at DESC);
CREATE INDEX idx_audit_action        ON audit_log(action);
