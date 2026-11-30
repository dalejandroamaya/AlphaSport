-- =====================================================================
--  Migration 005 · account sign-up (Organizador and Aficionado)
--  Accounts are created from the «Registrarse» screen and stored in
--  the usuarios table. Renames the ADMIN and VISITANTE roles to ORGANIZADOR
--  and AFICIONADO without losing any row, and stores username and email
--  in lower case (so UNIQUE ignores letter case).
--  Requires migration 004. Runs in a transaction and can be repeated.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'esquema_version')
       OR NOT EXISTS (SELECT 1 FROM esquema_version WHERE version >= 4) THEN
        RAISE EXCEPTION 'Ejecute antes database/migraciones/004_movimientos_division.sql.';
    END IF;
END $$;

-- 1. Role: drop the old check, widen the column ('ORGANIZADOR' has 11 letters) and migrate the rows.
ALTER TABLE usuarios DROP CONSTRAINT IF EXISTS usuarios_rol_check;
ALTER TABLE usuarios ALTER COLUMN rol TYPE VARCHAR(12);
UPDATE usuarios SET rol = 'ORGANIZADOR' WHERE rol = 'ADMIN';
UPDATE usuarios SET rol = 'AFICIONADO' WHERE rol = 'VISITANTE';
ALTER TABLE usuarios ALTER COLUMN rol SET DEFAULT 'AFICIONADO';
ALTER TABLE usuarios ADD CONSTRAINT usuarios_rol_check CHECK (rol IN ('ORGANIZADOR', 'AFICIONADO'));

-- 2. Username and email in lower case: «Ana» and «ana» are the same account.
UPDATE usuarios SET username = LOWER(TRIM(username)) WHERE username <> LOWER(TRIM(username));
UPDATE usuarios SET email = LOWER(TRIM(email)) WHERE email <> LOWER(TRIM(email));
ALTER TABLE usuarios DROP CONSTRAINT IF EXISTS usuarios_minusculas;
ALTER TABLE usuarios ADD CONSTRAINT usuarios_minusculas
    CHECK (username = LOWER(username) AND (email IS NULL OR email = LOWER(email)));

-- 3. Version 5 (only if missing).
INSERT INTO esquema_version (version)
SELECT 5 WHERE NOT EXISTS (SELECT 1 FROM esquema_version WHERE version = 5);

COMMIT;
