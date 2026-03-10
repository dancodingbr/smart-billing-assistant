-- Create billing schema (idempotent — Flyway also creates it via the schemas property)
CREATE SCHEMA IF NOT EXISTS billing;

-- ────────────────────────────────────────────────────────────────────────────
-- Enum types
-- ────────────────────────────────────────────────────────────────────────────
CREATE TYPE billing.line_item_category AS ENUM (
    'PLAN_FEE',
    'DATA',
    'VOICE',
    'SMS',
    'TAX',
    'ONE_TIME'
);

-- ────────────────────────────────────────────────────────────────────────────
-- customers
-- customer_id is the cross-service UUID (matches the claim in the JWT)
-- ────────────────────────────────────────────────────────────────────────────
CREATE TABLE billing.customers (
    customer_id    UUID PRIMARY KEY,
    account_status VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE'
                   CONSTRAINT customers_account_status_chk
                       CHECK (account_status IN ('ACTIVE', 'SUSPENDED', 'TERMINATED')),
    delinquent     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- ────────────────────────────────────────────────────────────────────────────
-- invoices
-- ────────────────────────────────────────────────────────────────────────────
CREATE TABLE billing.invoices (
    id                   UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id          UUID         NOT NULL REFERENCES billing.customers(customer_id),
    billing_period_start DATE         NOT NULL,
    billing_period_end   DATE         NOT NULL,
    due_date             DATE         NOT NULL,
    total_amount         NUMERIC(12,2) NOT NULL,
    status               VARCHAR(20)  NOT NULL DEFAULT 'OPEN'
                         CONSTRAINT invoices_status_chk
                             CHECK (status IN ('OPEN', 'PAID', 'OVERDUE')),
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX invoices_customer_id_idx ON billing.invoices(customer_id);

-- ────────────────────────────────────────────────────────────────────────────
-- invoice_line_items
-- usage_quantity / allowance_quantity support overage calculation (US-02)
-- ────────────────────────────────────────────────────────────────────────────
CREATE TABLE billing.invoice_line_items (
    id                 UUID                      PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id         UUID                      NOT NULL REFERENCES billing.invoices(id),
    category           billing.line_item_category NOT NULL,
    description        TEXT,
    amount             NUMERIC(12,2)             NOT NULL,
    usage_quantity     NUMERIC(12,3),
    usage_unit         VARCHAR(20),
    allowance_quantity NUMERIC(12,3),
    created_at         TIMESTAMPTZ               NOT NULL DEFAULT NOW()
);

CREATE INDEX invoice_line_items_invoice_id_idx ON billing.invoice_line_items(invoice_id);

-- ────────────────────────────────────────────────────────────────────────────
-- payments
-- last_updated_at reflects the overnight batch lag (US-05)
-- ────────────────────────────────────────────────────────────────────────────
CREATE TABLE billing.payments (
    id              UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id     UUID          NOT NULL REFERENCES billing.customers(customer_id),
    invoice_id      UUID          REFERENCES billing.invoices(id),
    status          VARCHAR(20)   NOT NULL
                    CONSTRAINT payments_status_chk
                        CHECK (status IN ('PAID', 'PENDING', 'OUTSTANDING')),
    amount          NUMERIC(12,2) NOT NULL,
    due_date        DATE,
    paid_at         TIMESTAMPTZ,
    last_updated_at TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

CREATE INDEX payments_customer_id_idx ON billing.payments(customer_id);

-- ────────────────────────────────────────────────────────────────────────────
-- disputes
-- filed_at is used for the 90-day window eligibility check (US-03)
-- ────────────────────────────────────────────────────────────────────────────
CREATE TABLE billing.disputes (
    id           UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id  UUID        NOT NULL REFERENCES billing.customers(customer_id),
    invoice_id   UUID        NOT NULL REFERENCES billing.invoices(id),
    line_item_id UUID        NOT NULL REFERENCES billing.invoice_line_items(id),
    reason       TEXT        NOT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'OPEN'
                 CONSTRAINT disputes_status_chk
                     CHECK (status IN ('OPEN', 'RESOLVED', 'REJECTED')),
    filed_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at  TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX disputes_customer_id_idx ON billing.disputes(customer_id);
