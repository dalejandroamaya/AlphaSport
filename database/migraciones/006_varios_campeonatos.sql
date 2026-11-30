-- =====================================================================
--  Migration 006 · several active championships
--  Each Organizer can have several active championships at once:
--  - drops the index that allowed a single ACTUAL championship;
--  - each tournament stores its owner (propietario_id, foreign key to usuarios);
--  - each news item belongs to a championship (torneo_id).
--  Runs after 005. Plain SQL (ALTER, UPDATE and INSERT with SELECT),
--  in a transaction, and can be repeated without changes.
-- =====================================================================
BEGIN;

-- 1. News per championship. Filled BEFORE dropping the index, while there is at most one ACTUAL.
--    If there is not exactly one (empty or already migrated database), no news item is touched.
ALTER TABLE noticias ADD COLUMN IF NOT EXISTS torneo_id INTEGER REFERENCES torneos (id) ON DELETE CASCADE;
CREATE INDEX IF NOT EXISTS noticias_torneo ON noticias (torneo_id);
UPDATE noticias
   SET torneo_id = (SELECT MIN(id) FROM torneos WHERE situacion = 'ACTUAL')
 WHERE torneo_id IS NULL
   AND (SELECT COUNT(*) FROM torneos WHERE situacion = 'ACTUAL') = 1;

-- 2. Several active championships.
DROP INDEX IF EXISTS torneos_un_actual;

-- 3. Owner of each tournament. If the owner's account is deleted, the tournament is left without organizer.
ALTER TABLE torneos ADD COLUMN IF NOT EXISTS propietario_id INTEGER REFERENCES usuarios (id) ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS torneos_propietario ON torneos (propietario_id);

-- 4. Tournaments without owner go to the oldest Organizer. If there is none yet, they stay ownerless:
--    the first Organizer who «takes» them from the application keeps them.
UPDATE torneos
   SET propietario_id = (SELECT MIN(id) FROM usuarios WHERE rol = 'ORGANIZADOR')
 WHERE propietario_id IS NULL;

-- 5. Version 6 (only if missing).
INSERT INTO esquema_version (version)
SELECT 6 WHERE NOT EXISTS (SELECT 1 FROM esquema_version WHERE version = 6);

COMMIT;
