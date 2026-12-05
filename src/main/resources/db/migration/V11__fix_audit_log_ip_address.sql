-- Hibernate expects varchar for String fields; convert inet → varchar
ALTER TABLE audit_log ALTER COLUMN ip_address TYPE VARCHAR(45) USING ip_address::text;
