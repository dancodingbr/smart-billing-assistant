-- Create provisioning schema (idempotent — Flyway also creates it via the schemas property)
CREATE SCHEMA IF NOT EXISTS provisioning;

-- ────────────────────────────────────────────────────────────────────────────
-- Enum types
-- ────────────────────────────────────────────────────────────────────────────
CREATE TYPE provisioning.plan_change_type AS ENUM (
    'UPGRADE',
    'DOWNGRADE'
);

CREATE TYPE provisioning.plan_change_status AS ENUM (
    'SCHEDULED',
    'APPLIED',
    'CANCELLED'
);

-- ────────────────────────────────────────────────────────────────────────────
-- plans
-- tier orders plans from cheapest (1) to most capable (N).
-- required_network_flags restricts eligibility to lines with matching flags.
-- available_regions restricts eligibility by customer region.
-- ────────────────────────────────────────────────────────────────────────────
CREATE TABLE provisioning.plans (
    id                      UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    name                    VARCHAR(100)  NOT NULL,
    tier                    INTEGER       NOT NULL,
    monthly_fee             NUMERIC(10,2) NOT NULL,
    data_allowance_gb       NUMERIC(10,3),             -- NULL = unlimited
    voice_minutes           INTEGER,                   -- NULL = unlimited
    sms_count               INTEGER,                   -- NULL = unlimited
    required_network_flags  TEXT[]        NOT NULL DEFAULT '{}',
    available_regions       TEXT[]        NOT NULL DEFAULT '{}',
    active                  BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

-- ────────────────────────────────────────────────────────────────────────────
-- customer_lines
-- customer_id is the cross-service UUID (matches the claim in the JWT).
-- network_flags determines which plans the line qualifies for.
-- ────────────────────────────────────────────────────────────────────────────
CREATE TABLE provisioning.customer_lines (
    customer_id      UUID        PRIMARY KEY,
    current_plan_id  UUID        NOT NULL REFERENCES provisioning.plans(id),
    network_flags    TEXT[]      NOT NULL DEFAULT '{}',
    region           VARCHAR(50),
    active           BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ────────────────────────────────────────────────────────────────────────────
-- plan_changes
-- Upgrades are applied immediately (effective_date = today).
-- Downgrades are scheduled to the next billing cycle start (US-04:S2).
-- ────────────────────────────────────────────────────────────────────────────
CREATE TABLE provisioning.plan_changes (
    id              UUID                              PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id     UUID                              NOT NULL REFERENCES provisioning.customer_lines(customer_id),
    from_plan_id    UUID                              NOT NULL REFERENCES provisioning.plans(id),
    to_plan_id      UUID                              NOT NULL REFERENCES provisioning.plans(id),
    change_type     provisioning.plan_change_type     NOT NULL,
    status          provisioning.plan_change_status   NOT NULL DEFAULT 'SCHEDULED',
    effective_date  DATE                              NOT NULL,
    requested_at    TIMESTAMPTZ                       NOT NULL DEFAULT NOW(),
    applied_at      TIMESTAMPTZ
);

CREATE INDEX plan_changes_customer_id_idx ON provisioning.plan_changes(customer_id);

-- ────────────────────────────────────────────────────────────────────────────
-- Seed data: 3 plans across tiers for testing (US-04)
-- ────────────────────────────────────────────────────────────────────────────
INSERT INTO provisioning.plans
    (id, name, tier, monthly_fee, data_allowance_gb, voice_minutes, sms_count, required_network_flags, available_regions)
VALUES
    ('00000000-0000-0000-0000-000000000001',
     'Basic Plan',    1, 20.00,  5.000, 100,  500, '{}',    '{US,CA}'),
    ('00000000-0000-0000-0000-000000000002',
     'Standard Plan', 2, 40.00, 20.000, NULL, NULL, '{}',    '{US,CA,EU}'),
    ('00000000-0000-0000-0000-000000000003',
     'Premium Plan',  3, 80.00,  NULL,  NULL, NULL, '{5G}',  '{US,CA,EU}');
