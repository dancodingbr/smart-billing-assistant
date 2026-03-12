-- Demo customer line — matches billing customer UUID and JWT default customer_id
INSERT INTO provisioning.customer_lines (customer_id, current_plan_id, network_flags, region)
VALUES ('00000000-0000-0000-0000-000000000001',
        '00000000-0000-0000-0000-000000000002',  -- Standard Plan
        '{}', 'US');
