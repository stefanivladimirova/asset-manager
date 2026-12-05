-- Hibernate sends IP fields as varchar, but columns are inet.
-- Hibernate sends status as varchar, but column is a custom enum type.
-- Converting both to varchar to fix type mismatches.

-- Fix IP columns
ALTER TABLE physical_servers
    ALTER COLUMN internal_ip TYPE VARCHAR(45) USING internal_ip::text,
    ALTER COLUMN public_ip   TYPE VARCHAR(45) USING public_ip::text,
    ALTER COLUMN ipmi_ip     TYPE VARCHAR(45) USING ipmi_ip::text;

-- Fix status column (drop default first, then alter type, then restore default)
ALTER TABLE physical_servers
    ALTER COLUMN status DROP DEFAULT;
ALTER TABLE physical_servers
    ALTER COLUMN status TYPE VARCHAR(50) USING status::text;
ALTER TABLE physical_servers
    ALTER COLUMN status SET DEFAULT 'REQUESTED';
ALTER TABLE physical_servers
    ALTER COLUMN status SET NOT NULL;

-- Fix server_status_transitions (from_status and to_status)
ALTER TABLE server_status_transitions
    ALTER COLUMN from_status TYPE VARCHAR(50) USING from_status::text,
    ALTER COLUMN to_status   TYPE VARCHAR(50) USING to_status::text;

-- Drop the enum type (no longer needed)
DROP TYPE IF EXISTS server_status;
