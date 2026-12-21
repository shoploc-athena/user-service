-- GLOP-164: a password chosen by someone else (association account created at startup, agents)
-- only works for the first login. Customers and merchants choose their own password: FALSE by default.
ALTER TABLE app_user ADD COLUMN password_change_required BOOLEAN NOT NULL DEFAULT FALSE;

-- Association accounts created before this migration still use the initial password
-- (no route allowed to change it), so they must change it too.
UPDATE app_user SET password_change_required = TRUE WHERE role = 'ASSOCIATION';
