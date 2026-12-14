-- Demo accounts of Lille (profile "demo", GLOP-109). Fictitious people, no real personal data.
-- Password of every account: see shoploc-infra/doc/DEMO.md (BCrypt hash below, never a production password).
-- The ids are fixed and shared with store-service: each merchant owns the store with the same number.
-- Idempotent: replaying this file never creates a duplicate (ON CONFLICT DO NOTHING).

-- Safety net: these rows belong to the Lille instance only.
DO $$
BEGIN
    IF '${city}' <> 'lille' THEN
        RAISE EXCEPTION 'Lille demo data cannot be loaded in city "%"', '${city}';
    END IF;
END $$;

INSERT INTO app_user (id, email, password_hash, first_name, last_name, role, status, email_verified)
VALUES
    ('00000000-0000-4000-8000-110000000001', 'client.lille@shoploc.example',
     '$2a$10$H6p1qQlLSrahZyrhdM88CuH3wDuBaKcYKGqMDP6IaStWrZZ907kom', 'Camille', 'Martin', 'CUSTOMER', 'ACTIVE', TRUE),
    ('00000000-0000-4000-8000-110000000011', 'commercant.lille@shoploc.example',
     '$2a$10$H6p1qQlLSrahZyrhdM88CuH3wDuBaKcYKGqMDP6IaStWrZZ907kom', 'Louis', 'Dubois', 'MERCHANT', 'ACTIVE', TRUE),
    ('00000000-0000-4000-8000-110000000012', 'epicerie.lille@shoploc.example',
     '$2a$10$H6p1qQlLSrahZyrhdM88CuH3wDuBaKcYKGqMDP6IaStWrZZ907kom', 'Inès', 'Lefebvre', 'MERCHANT', 'ACTIVE', TRUE),
    ('00000000-0000-4000-8000-110000000013', 'librairie.lille@shoploc.example',
     '$2a$10$H6p1qQlLSrahZyrhdM88CuH3wDuBaKcYKGqMDP6IaStWrZZ907kom', 'Hugo', 'Lambert', 'MERCHANT', 'ACTIVE', TRUE)
ON CONFLICT DO NOTHING;
