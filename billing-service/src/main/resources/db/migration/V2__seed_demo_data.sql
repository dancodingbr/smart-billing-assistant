-- Demo customer (UUID matches the default token from scripts/generate-token.sh)
INSERT INTO billing.customers (customer_id, account_status, delinquent)
VALUES ('00000000-0000-0000-0000-000000000001', 'ACTIVE', FALSE);

-- Previous billing cycle invoice (Feb 2026)
INSERT INTO billing.invoices (id, customer_id, billing_period_start, billing_period_end, due_date, total_amount, status)
VALUES ('10000000-0000-0000-0000-000000000001',
        '00000000-0000-0000-0000-000000000001',
        '2026-02-01', '2026-02-28', '2026-03-15', 67.50, 'PAID');

INSERT INTO billing.invoice_line_items (invoice_id, category, description, amount, usage_quantity, usage_unit, allowance_quantity)
VALUES
    ('10000000-0000-0000-0000-000000000001', 'PLAN_FEE', 'Standard Plan - Feb 2026',     40.00, NULL,  NULL,  NULL),
    ('10000000-0000-0000-0000-000000000001', 'DATA',     'Data usage - 18.5 GB of 20 GB', 0.00, 18.5, 'GB',  20.0),
    ('10000000-0000-0000-0000-000000000001', 'TAX',      'Regulatory fees',               7.50, NULL,  NULL,  NULL),
    ('10000000-0000-0000-0000-000000000001', 'VOICE',    'Voice - included',             20.00, NULL,  NULL,  NULL);

-- Current billing cycle invoice (Mar 2026) — with data overage
INSERT INTO billing.invoices (id, customer_id, billing_period_start, billing_period_end, due_date, total_amount, status)
VALUES ('10000000-0000-0000-0000-000000000002',
        '00000000-0000-0000-0000-000000000001',
        '2026-03-01', '2026-03-31', '2026-04-15', 112.00, 'OPEN');

INSERT INTO billing.invoice_line_items (id, invoice_id, category, description, amount, usage_quantity, usage_unit, allowance_quantity)
VALUES
    ('20000000-0000-0000-0000-000000000001',
     '10000000-0000-0000-0000-000000000002', 'PLAN_FEE', 'Standard Plan - Mar 2026',      40.00, NULL,   NULL, NULL),
    ('20000000-0000-0000-0000-000000000002',
     '10000000-0000-0000-0000-000000000002', 'DATA',     'Data usage - 26.2 GB of 20 GB', 31.00, 26.2, 'GB',  20.0),
    ('20000000-0000-0000-0000-000000000003',
     '10000000-0000-0000-0000-000000000002', 'TAX',      'Regulatory fees',                9.00, NULL,   NULL, NULL),
    ('20000000-0000-0000-0000-000000000004',
     '10000000-0000-0000-0000-000000000002', 'ONE_TIME', 'SIM replacement fee',           12.00, NULL,   NULL, NULL),
    ('20000000-0000-0000-0000-000000000005',
     '10000000-0000-0000-0000-000000000002', 'VOICE',    'Voice - included',              20.00, NULL,   NULL, NULL);

-- Payment record
INSERT INTO billing.payments (customer_id, invoice_id, status, amount, due_date, paid_at)
VALUES ('00000000-0000-0000-0000-000000000001',
        '10000000-0000-0000-0000-000000000001',
        'PAID', 67.50, '2026-03-15', '2026-03-10 09:00:00+00');
