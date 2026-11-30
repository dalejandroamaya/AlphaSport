-- =====================================================================
--  Migration 009 · Mi perfil: verify the email
--  Adds to usuarios whether the email is verified and the pending
--  verification code: its hash (never the code), when it expires
--  (15 minutes) and the failed attempts (at most 5). Existing
--  accounts keep an unverified email.
--  Runs after 008. Only ALTER TABLE ... ADD COLUMN, in a
--  transaction, and can be repeated (IF NOT EXISTS).
-- =====================================================================
BEGIN;

ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS correo_verificado BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS codigo_verificacion VARCHAR(255);
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS codigo_vence TIMESTAMP;
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS codigo_intentos INTEGER NOT NULL DEFAULT 0;

INSERT INTO esquema_version (version)
SELECT 9 WHERE NOT EXISTS (SELECT 1 FROM esquema_version WHERE version = 9);

COMMIT;
