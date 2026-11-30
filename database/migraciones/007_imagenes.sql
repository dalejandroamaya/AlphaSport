-- =====================================================================
--  Migration 007 · images in the database
--  Player photos, team crests and news photos move from the
--  datos/imagenes folder of each computer to the imagenes table,
--  so everyone using the same database sees them (for example
--  a cloud database such as Neon). The program uploads the images
--  already in datos/imagenes the first time it opens.
--  Runs after 006. In a transaction and can be repeated.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM esquema_version WHERE version >= 6) THEN
        RAISE EXCEPTION 'Ejecute antes database/migraciones/006_varios_campeonatos.sql.';
    END IF;
END $$;

-- nombre: the same name stored in jugadores.foto, equipos.escudo and noticias.imagen_ruta (jugador-…, escudo-…, noticia-…).
CREATE TABLE IF NOT EXISTS imagenes (
    nombre  VARCHAR(80) PRIMARY KEY,
    datos   BYTEA       NOT NULL,
    creada  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO esquema_version (version)
SELECT 7 WHERE NOT EXISTS (SELECT 1 FROM esquema_version WHERE version = 7);

COMMIT;
