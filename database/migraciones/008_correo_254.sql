-- =====================================================================
--  Migration 008 · emails up to 254 characters
--  Sign-up accepts emails up to 254 characters (the maximum for an
--  email); the email column had 120. It only widens the column and does not
--  change or delete any data. The program requires it (schema version 8).
--  Runs after 007. In a transaction and can be repeated.
-- =====================================================================
BEGIN;

ALTER TABLE usuarios ALTER COLUMN email TYPE VARCHAR(254);

INSERT INTO esquema_version (version)
SELECT 8 WHERE NOT EXISTS (SELECT 1 FROM esquema_version WHERE version = 8);

COMMIT;
