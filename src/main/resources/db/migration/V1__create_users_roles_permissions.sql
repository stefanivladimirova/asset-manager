-- V1__create_users_roles_permissions.sql
-- Потребители, роли, права и техните релации

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- Роли
CREATE TABLE roles (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(50) NOT NULL UNIQUE,
    description VARCHAR(255)
);

-- Права (fine-grained permissions)
CREATE TABLE permissions (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(100) NOT NULL UNIQUE,
    description VARCHAR(255)
);

-- Релация роля <-> права
CREATE TABLE role_permissions (
    role_id       BIGINT NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    permission_id BIGINT NOT NULL REFERENCES permissions(id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, permission_id)
);

-- Потребители
CREATE TABLE users (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    username            VARCHAR(50)  NOT NULL UNIQUE,
    email               VARCHAR(255) NOT NULL UNIQUE,
    password_hash       VARCHAR(255) NOT NULL,
    full_name           VARCHAR(255),
    department          VARCHAR(255),
    totp_secret         VARCHAR(255),           -- AES-encrypted
    mfa_enabled         BOOLEAN      NOT NULL DEFAULT FALSE,
    is_active           BOOLEAN      NOT NULL DEFAULT TRUE,
    force_password_change BOOLEAN    NOT NULL DEFAULT FALSE,
    last_login_at       TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- Релация потребител <-> роли
CREATE TABLE user_roles (
    user_id UUID   NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id BIGINT NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, role_id)
);

-- Refresh токени
CREATE TABLE refresh_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(255) NOT NULL UNIQUE,
    expires_at  TIMESTAMPTZ  NOT NULL,
    revoked     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- Индекси
CREATE INDEX idx_users_username    ON users(username);
CREATE INDEX idx_users_email       ON users(email);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens(user_id);
CREATE INDEX idx_refresh_tokens_hash ON refresh_tokens(token_hash);

-- -------------------------------------------------------
-- Seed: роли
-- -------------------------------------------------------
INSERT INTO roles (name, description) VALUES
    ('SYSTEM_ADMIN',       'Пълни права върху системата'),
    ('AUDITOR',            'Само четене на одит журнала и всички данни'),
    ('TEACHER',            'Подаване на заявки и управление на собствени VM'),
    ('RESEARCHER',         'Подаване на заявки и управление на собствени VM'),
    ('HEAD_OF_DEPT',       'Одобряване на заявки на ниво катедра'),
    ('PROCUREMENT_SPEC',   'Управление на доставки и оферти'),
    ('FINANCIAL_MANAGER',  'Одобряване на финансови заявки и преглед на разходи'),
    ('WAREHOUSE',          'Регистриране на доставки и инвентар'),
    ('STUDENT',            'Достъп само до собствена VM');

-- -------------------------------------------------------
-- Seed: права
-- -------------------------------------------------------
INSERT INTO permissions (name, description) VALUES
    -- Сървъри
    ('SERVER_VIEW',           'Преглед на сървъри'),
    ('SERVER_CREATE',         'Регистриране на нов сървър'),
    ('SERVER_EDIT',           'Редактиране на сървър'),
    ('SERVER_DECOMMISSION',   'Бракуване на сървър (изисква MFA)'),
    ('SERVER_LIFECYCLE',      'Промяна на статус на сървър чрез State Machine'),
    -- Виртуални машини
    ('VM_VIEW',               'Преглед на VM и контейнери'),
    ('VM_CREATE',             'Създаване на VM / контейнер'),
    ('VM_EDIT',               'Редактиране на VM / контейнер'),
    ('VM_DELETE',             'Изтриване на VM / контейнер'),
    ('VM_VIEW_OWN',           'Преглед само на собствени VM'),
    -- Заявки (М1)
    ('REQUEST_SUBMIT',        'Подаване на заявка за ресурс'),
    ('REQUEST_VIEW_ALL',      'Преглед на всички заявки'),
    ('REQUEST_APPROVE_DEPT',  'Одобряване на заявки на ниво катедра'),
    -- Снабдяване (М2–М3)
    ('PROCUREMENT_MANAGE',    'Управление на оферти и поръчки'),
    ('PROCUREMENT_APPROVE',   'Финансово одобряване на поръчки (изисква MFA)'),
    -- Поддръжка (М8–М9)
    ('MAINTENANCE_MANAGE',    'Регистриране и управление на поддръжка'),
    -- Потребители
    ('USER_VIEW',             'Преглед на потребители'),
    ('USER_MANAGE',           'Създаване и редактиране на потребители'),
    ('USER_ROLE_CHANGE',      'Промяна на роли на потребител (изисква MFA)'),
    -- Одит
    ('AUDIT_VIEW',            'Четене на одит журнала'),
    -- Финанси
    ('FINANCE_VIEW',          'Преглед на финансови данни и амортизация');

-- -------------------------------------------------------
-- Seed: права по роля
-- -------------------------------------------------------
-- SYSTEM_ADMIN — всичко
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'SYSTEM_ADMIN';

-- AUDITOR — само четене
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'AUDITOR'
  AND p.name IN ('SERVER_VIEW', 'VM_VIEW', 'REQUEST_VIEW_ALL', 'AUDIT_VIEW',
                 'USER_VIEW', 'FINANCE_VIEW');

-- TEACHER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'TEACHER'
  AND p.name IN ('SERVER_VIEW', 'VM_VIEW_OWN', 'REQUEST_SUBMIT');

-- RESEARCHER — като Teacher
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'RESEARCHER'
  AND p.name IN ('SERVER_VIEW', 'VM_VIEW_OWN', 'REQUEST_SUBMIT');

-- HEAD_OF_DEPT
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'HEAD_OF_DEPT'
  AND p.name IN ('SERVER_VIEW', 'VM_VIEW', 'REQUEST_VIEW_ALL',
                 'REQUEST_APPROVE_DEPT', 'USER_VIEW');

-- PROCUREMENT_SPEC
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'PROCUREMENT_SPEC'
  AND p.name IN ('SERVER_VIEW', 'PROCUREMENT_MANAGE', 'REQUEST_VIEW_ALL');

-- FINANCIAL_MANAGER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'FINANCIAL_MANAGER'
  AND p.name IN ('SERVER_VIEW', 'PROCUREMENT_APPROVE', 'REQUEST_VIEW_ALL',
                 'FINANCE_VIEW');

-- WAREHOUSE
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'WAREHOUSE'
  AND p.name IN ('SERVER_VIEW', 'SERVER_CREATE', 'SERVER_EDIT');

-- STUDENT
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'STUDENT'
  AND p.name IN ('VM_VIEW_OWN');

-- -------------------------------------------------------
-- Seed: системен администратор (парола: Admin@1234)
-- BCrypt hash на 'Admin@1234'
-- -------------------------------------------------------
INSERT INTO users (username, email, password_hash, full_name, is_active)
VALUES ('admin', 'admin@assetmanager.bg',
        '$2a$12$e0MYzXyjpJS7Pd0RVvHwHe3t5YK0MJN2YLDuFaUQWj4s6BaT8GXNK',
        'Системен Администратор', TRUE);

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r
WHERE u.username = 'admin' AND r.name = 'SYSTEM_ADMIN';
