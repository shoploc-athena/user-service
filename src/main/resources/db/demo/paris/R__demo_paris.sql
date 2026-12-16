-- Demo accounts of Paris (profile "demo", GLOP-109): the minimal city, used to show that cities are isolated.
-- Fictitious people, no real personal data. Password: see shoploc-infra/doc/DEMO.md.
-- The merchant owns the Paris store of store-service (same id).
-- Idempotent: replaying this file never creates a duplicate (ON CONFLICT DO NOTHING).

-- Safety net: these rows belong to the Paris instance only.
DO $$
BEGIN
    IF '${city}' <> 'paris' THEN
        RAISE EXCEPTION 'Paris demo data cannot be loaded in city "%"', '${city}';
    END IF;
END $$;

INSERT INTO app_user (id, email, password_hash, first_name, last_name, role, status, email_verified)
VALUES
    ('00000000-0000-4000-8000-210000000001', 'client.paris@shoploc.example',
     '$2a$10$H6p1qQlLSrahZyrhdM88CuH3wDuBaKcYKGqMDP6IaStWrZZ907kom', 'Léa', 'Moreau', 'CUSTOMER', 'ACTIVE', TRUE),
    ('00000000-0000-4000-8000-210000000011', 'commercant.paris@shoploc.example',
     '$2a$10$H6p1qQlLSrahZyrhdM88CuH3wDuBaKcYKGqMDP6IaStWrZZ907kom', 'Nathan', 'Petit', 'MERCHANT', 'ACTIVE', TRUE)
ON CONFLICT DO NOTHING;
