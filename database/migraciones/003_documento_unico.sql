-- =====================================================================
--  Migration 003 · one document per player
--  In each tournament, a document number belongs to a single active player
--  (ignoring spaces and case; players without a document are allowed).
--  Requires migration 002. Runs in a transaction and can be repeated.
--  If repeated documents already exist, nothing changes and they are listed.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'esquema_version')
       OR NOT EXISTS (SELECT 1 FROM esquema_version WHERE version >= 2) THEN
        RAISE EXCEPTION 'Ejecute antes database/migraciones/002_personas.sql.';
    END IF;
END $$;

DO $$
DECLARE
    repetidos TEXT;
BEGIN
    IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'jugadores_documento_unico'
               AND conrelid = (current_schema() || '.jugadores')::regclass) THEN
        RETURN; -- already applied
    END IF;
    SELECT string_agg(t.nombre || ': documento ' || x.documento || ' (' || x.quienes || ')', '; ')
      INTO repetidos
      FROM (SELECT j.torneo_id, min(j.documento) AS documento,
                   string_agg('#' || j.dorsal || ' ' || j.nombre || ' [id ' || j.id || ']', ', ' ORDER BY j.dorsal) AS quienes
              FROM jugadores j
             WHERE j.activo AND regexp_replace(j.documento, '\s', '', 'g') <> ''
             GROUP BY j.torneo_id, upper(regexp_replace(j.documento, '\s', '', 'g'))
            HAVING COUNT(*) > 1) x
      JOIN torneos t ON t.id = x.torneo_id;
    IF repetidos IS NOT NULL THEN
        RAISE EXCEPTION 'Hay jugadores con el mismo documento: %. Corríjalos en pgAdmin (UPDATE jugadores SET documento = ''nuevo'' WHERE id = ...;) y vuelva a ejecutar esta migración.', repetidos;
    END IF;
    ALTER TABLE jugadores ADD CONSTRAINT jugadores_documento_unico
        EXCLUDE USING btree (torneo_id WITH =, (upper(regexp_replace(documento, '\s', '', 'g'))) WITH =)
        WHERE (activo AND regexp_replace(documento, '\s', '', 'g') <> '') DEFERRABLE INITIALLY DEFERRED;
END $$;

INSERT INTO esquema_version (version) VALUES (3) ON CONFLICT DO NOTHING;

COMMIT;
