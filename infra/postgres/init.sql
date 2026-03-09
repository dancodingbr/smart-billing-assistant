-- Create schemas for each service (Flyway will own migrations within each schema)
CREATE SCHEMA IF NOT EXISTS billing;
CREATE SCHEMA IF NOT EXISTS provisioning;
