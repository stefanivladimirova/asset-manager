CREATE TABLE repair_costs (
    id             BIGSERIAL PRIMARY KEY,
    server_id      UUID NOT NULL REFERENCES physical_servers(id) ON DELETE CASCADE,
    repair_date    DATE NOT NULL,
    amount         NUMERIC(12,2) NOT NULL,
    description    VARCHAR(500) NOT NULL,
    under_warranty BOOLEAN NOT NULL DEFAULT FALSE,
    recorded_by_id UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_repair_costs_server_id ON repair_costs(server_id);
