-- Demo seed data — bcrypt hash of 'P@ssw0rd123!' (cost=12)
-- Verified hash for the seeded demo password:
-- $2b$12$jXTvmNDLj19tu4/4xmCiee3d5X.DGY/GMd6TnodP7OnhmURvwPYR2

INSERT INTO "user" (id, email, password_hash, role, display_name) VALUES
    ('11111111-1111-1111-1111-111111111111', 'policyholder@allianz-demo.com',
     '$2b$12$jXTvmNDLj19tu4/4xmCiee3d5X.DGY/GMd6TnodP7OnhmURvwPYR2',
     'POLICYHOLDER', 'John Smith'),

    ('22222222-2222-2222-2222-222222222222', 'handler@allianz-demo.com',
     '$2b$12$jXTvmNDLj19tu4/4xmCiee3d5X.DGY/GMd6TnodP7OnhmURvwPYR2',
     'CLAIMS_HANDLER', 'Sarah Johnson'),

    ('33333333-3333-3333-3333-333333333333', 'adjuster@allianz-demo.com',
     '$2b$12$jXTvmNDLj19tu4/4xmCiee3d5X.DGY/GMd6TnodP7OnhmURvwPYR2',
     'CLAIMS_ADJUSTER', 'Alice Chen'),

    ('44444444-4444-4444-4444-444444444444', 'manager@allianz-demo.com',
     '$2b$12$jXTvmNDLj19tu4/4xmCiee3d5X.DGY/GMd6TnodP7OnhmURvwPYR2',
     'CLAIMS_MANAGER', 'Robert Thompson'),

    ('55555555-5555-5555-5555-555555555555', 'adjuster2@allianz-demo.com',
     '$2b$12$jXTvmNDLj19tu4/4xmCiee3d5X.DGY/GMd6TnodP7OnhmURvwPYR2',
     'CLAIMS_ADJUSTER', 'David Wilson');

-- Demo policies
INSERT INTO policy (id, policy_number, vehicle_registration, policyholder_name, coverage_type, coverage_limit, deductible, status) VALUES
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', 'POL-123456', 'AB12 CDE', 'John Smith',      'Comprehensive', 50000.00, 500.00, 'ACTIVE'),
    ('bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', 'POL-123457', 'XY67 ZAB', 'Jane Doe',        'Third Party',   25000.00, 250.00, 'ACTIVE'),
    ('cccccccc-cccc-cccc-cccc-cccccccccccc', 'POL-123458', 'MN34 OPQ', 'Robert Brown',    'Comprehensive', 75000.00, 750.00, 'ACTIVE'),
    ('dddddddd-dddd-dddd-dddd-dddddddddddd', 'POL-123459', 'ZZ99 ZZZ', 'Old Customer',    'Third Party',   10000.00, 200.00, 'INACTIVE');
