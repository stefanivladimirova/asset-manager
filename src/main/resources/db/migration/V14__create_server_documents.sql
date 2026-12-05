-- V14__create_server_documents.sql
-- Uploaded document files attached to physical servers

CREATE TABLE server_documents (
    id              BIGSERIAL    PRIMARY KEY,
    server_id       UUID         NOT NULL REFERENCES physical_servers(id) ON DELETE CASCADE,
    original_name   VARCHAR(500) NOT NULL,
    stored_name     VARCHAR(500) NOT NULL,       -- UUID-based filename on disk
    mime_type       VARCHAR(200),
    size_bytes      BIGINT,
    uploaded_by_id  UUID         REFERENCES users(id) ON DELETE SET NULL,
    uploaded_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_server_documents_server ON server_documents(server_id);
