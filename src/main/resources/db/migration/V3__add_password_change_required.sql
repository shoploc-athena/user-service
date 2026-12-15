-- GLOP-164: a password chosen by someone else (association account created at startup, agents)
-- only works for the first login. Existing rows get FALSE: their owners already use their password.
ALTER TABLE app_user ADD COLUMN password_change_required BOOLEAN NOT NULL DEFAULT FALSE;
