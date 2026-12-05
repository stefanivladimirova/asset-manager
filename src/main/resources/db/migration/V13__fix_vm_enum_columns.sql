-- V13: Convert remaining PostgreSQL enum types to VARCHAR so Hibernate doesn't throw type mismatch.
-- virtual_machines.type (vm_type) and virtual_machines.status (vm_status)
-- vm_status_transitions.from_status / to_status

-- Fix virtual_machines.type
ALTER TABLE virtual_machines ALTER COLUMN type DROP DEFAULT;
ALTER TABLE virtual_machines ALTER COLUMN type TYPE VARCHAR(50) USING type::text;
ALTER TABLE virtual_machines ALTER COLUMN type SET NOT NULL;

-- Fix virtual_machines.status
ALTER TABLE virtual_machines ALTER COLUMN status DROP DEFAULT;
ALTER TABLE virtual_machines ALTER COLUMN status TYPE VARCHAR(50) USING status::text;
ALTER TABLE virtual_machines ALTER COLUMN status SET DEFAULT 'CREATING';
ALTER TABLE virtual_machines ALTER COLUMN status SET NOT NULL;

-- Fix vm_status_transitions
ALTER TABLE vm_status_transitions ALTER COLUMN from_status TYPE VARCHAR(50) USING from_status::text;
ALTER TABLE vm_status_transitions ALTER COLUMN to_status   TYPE VARCHAR(50) USING to_status::text;

-- Drop the enum types (no longer needed)
DROP TYPE IF EXISTS vm_type;
DROP TYPE IF EXISTS vm_status;
