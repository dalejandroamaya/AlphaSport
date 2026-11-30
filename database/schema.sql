-- =====================================================================
--  AlphaSport · database schema (PostgreSQL 14 or later)
--  Run ONCE on the alphasport_db database (see README_DB.md).
--  Runs in a single transaction: if anything fails (for example, the
--  tables already exist) nothing changes. It never deletes data.
-- =====================================================================
BEGIN;

-- Schema version; every file in database/migraciones raises it.
CREATE TABLE esquema_version (
    version      INTEGER PRIMARY KEY,
    aplicada_en  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
INSERT INTO esquema_version (version) VALUES (9);

-- ---------------------------------------------------------------- users
-- Accounts created with «Registrarse»: username and email in lower case, unique regardless of letter case.
CREATE TABLE usuarios (
    id              SERIAL PRIMARY KEY,
    nombre          VARCHAR(80)  NOT NULL,
    username        VARCHAR(40)  NOT NULL UNIQUE,
    email           VARCHAR(254) UNIQUE,
    password_hash   VARCHAR(255) NOT NULL,
    rol             VARCHAR(12)  NOT NULL DEFAULT 'AFICIONADO' CONSTRAINT usuarios_rol_check CHECK (rol IN ('ORGANIZADOR', 'AFICIONADO')),
    fecha_registro  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    -- Mi perfil: verified email via a 6-digit code (only its hash is stored) that expires after 15 minutes.
    correo_verificado   BOOLEAN      NOT NULL DEFAULT FALSE,
    codigo_verificacion VARCHAR(255),
    codigo_vence        TIMESTAMP,
    codigo_intentos     INTEGER      NOT NULL DEFAULT 0,
    CONSTRAINT usuarios_minusculas CHECK (username = LOWER(username) AND (email IS NULL OR email = LOWER(email)))
);

-- ---------------------------------------------------------------- tournaments
-- ACTUAL = active championship (several may exist, each with its owner); ARCHIVADO = full copy kept in the history.
-- «version» increases on every save so the desktop and the web detect each other's changes.
CREATE TABLE torneos (
    id                         SERIAL PRIMARY KEY,
    codigo                     VARCHAR(40)  NOT NULL,
    situacion                  VARCHAR(10)  NOT NULL DEFAULT 'ACTUAL' CHECK (situacion IN ('ACTUAL', 'ARCHIVADO')),
    propietario_id             INTEGER      REFERENCES usuarios (id) ON DELETE SET NULL,  -- organizer who created it (NULL = no owner)
    nombre                     VARCHAR(200) NOT NULL,
    formato                    VARCHAR(30)  NOT NULL CHECK (formato IN ('LIGA', 'ELIMINACION_DIRECTA',
                                   'GRUPOS_Y_ELIMINATORIA', 'TORNEO_CORTO', 'SUIZO', 'DOBLE_ELIMINACION')),
    version                    INTEGER      NOT NULL DEFAULT 1,
    paso_actual                INTEGER      NOT NULL DEFAULT 0,
    campeon_id                 INTEGER,     -- FK to equipos (added further below)
    semilla                    BIGINT       NOT NULL DEFAULT 0,
    fecha_archivo              DATE,
    -- next internal numbers (never reused, even if a team or player is deleted)
    siguiente_equipo           INTEGER      NOT NULL DEFAULT 1,
    siguiente_jugador          INTEGER      NOT NULL DEFAULT 1,
    siguiente_partido          INTEGER      NOT NULL DEFAULT 1,
    -- tournament rules
    puntos_victoria            INTEGER      NOT NULL DEFAULT 3,
    puntos_empate              INTEGER      NOT NULL DEFAULT 1,
    ida_y_vuelta               BOOLEAN      NOT NULL DEFAULT FALSE,
    eliminatoria_ida_y_vuelta  BOOLEAN      NOT NULL DEFAULT FALSE,
    final_unica                BOOLEAN      NOT NULL DEFAULT TRUE,
    sorteo_aleatorio           BOOLEAN      NOT NULL DEFAULT TRUE,
    tamano_grupo               INTEGER      NOT NULL DEFAULT 4,
    clasificados_por_grupo     INTEGER      NOT NULL DEFAULT 2,
    clasificados_playoff       INTEGER      NOT NULL DEFAULT 8,
    tipo_playoff               VARCHAR(20)  NOT NULL DEFAULT 'LLAVE',
    ventaja_deportiva          BOOLEAN      NOT NULL DEFAULT TRUE,
    rondas_suizo               INTEGER      NOT NULL DEFAULT 8,
    directos_suizo             INTEGER      NOT NULL DEFAULT 8,
    repechaje_suizo            INTEGER      NOT NULL DEFAULT 16,
    gran_final_con_reinicio    BOOLEAN      NOT NULL DEFAULT TRUE,
    cantidad_divisiones        INTEGER      NOT NULL DEFAULT 1 CHECK (cantidad_divisiones BETWEEN 1 AND 6),
    ascensos                   INTEGER      NOT NULL DEFAULT 2 CHECK (ascensos >= 0),
    creado_en                  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actualizado_en             TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (codigo, situacion)
);
CREATE INDEX torneos_propietario ON torneos (propietario_id);

-- Tie-breaker criteria of the tournament, in order.
CREATE TABLE torneo_criterios (
    torneo_id  INTEGER     NOT NULL REFERENCES torneos (id) ON DELETE CASCADE,
    orden      INTEGER     NOT NULL,
    criterio   VARCHAR(30) NOT NULL,
    PRIMARY KEY (torneo_id, orden)
);

-- Liga A (index 0), Liga B (1)... Every tournament has at least one.
CREATE TABLE divisiones (
    id         SERIAL PRIMARY KEY,
    torneo_id  INTEGER     NOT NULL REFERENCES torneos (id) ON DELETE CASCADE,
    indice     INTEGER     NOT NULL CHECK (indice >= 0),
    nombre     VARCHAR(40) NOT NULL,
    UNIQUE (torneo_id, indice)
);

-- ---------------------------------------------------------------- teams
-- «numero» is the id the program uses inside each tournament.
CREATE TABLE equipos (
    id           SERIAL PRIMARY KEY,
    torneo_id    INTEGER      NOT NULL REFERENCES torneos (id) ON DELETE CASCADE,
    numero       INTEGER      NOT NULL,
    nombre       VARCHAR(200) NOT NULL,
    estadio      VARCHAR(200) NOT NULL DEFAULT '',
    escudo_ruta  VARCHAR(255),
    division_id  INTEGER      NOT NULL REFERENCES divisiones (id),
    retirado     BOOLEAN      NOT NULL DEFAULT FALSE,
    orden        INTEGER      NOT NULL DEFAULT 0,
    UNIQUE (torneo_id, numero)
);
CREATE INDEX equipos_division ON equipos (division_id);

ALTER TABLE torneos ADD CONSTRAINT torneos_campeon_fk
    FOREIGN KEY (campeon_id) REFERENCES equipos (id) ON DELETE SET NULL;

CREATE TABLE directores_tecnicos (
    equipo_id     INTEGER PRIMARY KEY REFERENCES equipos (id) ON DELETE CASCADE,
    nombre        VARCHAR(200) NOT NULL,
    documento     VARCHAR(60)  NOT NULL DEFAULT '',
    nacionalidad  VARCHAR(80)  NOT NULL DEFAULT ''
);

-- The person behind each player: the same in every season and history copy.
-- codigo is a UUID created by the program, so a backup from another database never mixes with this one.
-- Not deleted with the tournament: it is the key for the player history and the Fantasy module.
CREATE TABLE personas (
    id         SERIAL PRIMARY KEY,
    codigo     UUID         NOT NULL UNIQUE,
    nombre     VARCHAR(200) NOT NULL,
    documento  VARCHAR(60)  NOT NULL DEFAULT '',
    creado_en  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- A player who leaves the squad is not deleted (activo = FALSE): goals, cards and votes still reference it.
-- nombre and documento are those of that season; persona_id identifies the person.
CREATE TABLE jugadores (
    id          SERIAL PRIMARY KEY,
    torneo_id   INTEGER      NOT NULL REFERENCES torneos (id) ON DELETE CASCADE,
    equipo_id   INTEGER      NOT NULL REFERENCES equipos (id) ON DELETE CASCADE,
    persona_id  INTEGER      NOT NULL REFERENCES personas (id),
    numero      INTEGER      NOT NULL,
    nombre      VARCHAR(200) NOT NULL,
    documento   VARCHAR(60)  NOT NULL DEFAULT '',
    dorsal      INTEGER      NOT NULL CHECK (dorsal BETWEEN 0 AND 99),
    posicion    VARCHAR(60)  NOT NULL DEFAULT '',
    es_capitan  BOOLEAN      NOT NULL DEFAULT FALSE,
    foto_ruta   VARCHAR(255),
    activo      BOOLEAN      NOT NULL DEFAULT TRUE,
    orden       INTEGER      NOT NULL DEFAULT 0,
    UNIQUE (torneo_id, numero),
    -- Unique shirt number in the squad, checked at commit time so two players can swap numbers.
    CONSTRAINT jugadores_dorsal_unico EXCLUDE USING btree (equipo_id WITH =, dorsal WITH =)
        WHERE (activo) DEFERRABLE INITIALLY DEFERRED,
    -- A document belongs to a single player of the tournament (ignoring spaces and case; players without a document are allowed).
    CONSTRAINT jugadores_documento_unico
        EXCLUDE USING btree (torneo_id WITH =, (upper(regexp_replace(documento, '\s', '', 'g'))) WITH =)
        WHERE (activo AND regexp_replace(documento, '\s', '', 'g') <> '') DEFERRABLE INITIALLY DEFERRED
);
CREATE UNIQUE INDEX jugadores_un_capitan ON jugadores (equipo_id) WHERE es_capitan AND activo;
-- A person plays only once in each tournament.
CREATE UNIQUE INDEX jugadores_persona_unica ON jugadores (torneo_id, persona_id);
CREATE INDEX jugadores_persona ON jugadores (persona_id);

-- Promotions and relegations each season started with: the team's previous division, its new one and
-- its final position (record of the season change).
CREATE TABLE movimientos_division (
    id                  SERIAL PRIMARY KEY,
    torneo_id           INTEGER      NOT NULL REFERENCES torneos (id) ON DELETE CASCADE,  -- the new season
    equipo_id           INTEGER      NOT NULL REFERENCES equipos (id) ON DELETE CASCADE,
    division_anterior   INTEGER      NOT NULL CHECK (division_anterior >= 0),
    division_nueva      INTEGER      NOT NULL CHECK (division_nueva >= 0),
    puesto              INTEGER      NOT NULL CHECK (puesto >= 1),                         -- within its division, when the season closed
    temporada_anterior  VARCHAR(200) NOT NULL,
    UNIQUE (torneo_id, equipo_id),
    CHECK (division_anterior <> division_nueva)
);

-- ---------------------------------------------------------------- phases
CREATE TABLE fases (
    id                 SERIAL PRIMARY KEY,
    torneo_id          INTEGER      NOT NULL REFERENCES torneos (id) ON DELETE CASCADE,
    indice             INTEGER      NOT NULL,
    nombre             VARCHAR(120) NOT NULL,
    tipo               VARCHAR(20)  NOT NULL CHECK (tipo IN ('LIGA', 'GRUPOS', 'SUIZO', 'ELIMINATORIA', 'DOBLE_ELIMINACION')),
    paso_inicio        INTEGER      NOT NULL DEFAULT 0,
    ida_y_vuelta       BOOLEAN      NOT NULL DEFAULT FALSE,
    final_unica        BOOLEAN      NOT NULL DEFAULT TRUE,
    ventaja_deportiva  BOOLEAN      NOT NULL DEFAULT FALSE,
    max_rondas         INTEGER      NOT NULL DEFAULT 0,
    rondas_suizo       INTEGER      NOT NULL DEFAULT 0,
    con_reinicio       BOOLEAN      NOT NULL DEFAULT FALSE,
    es_divisiones      BOOLEAN      NOT NULL DEFAULT FALSE,
    cantidad_grupos    INTEGER      NOT NULL DEFAULT 0,
    UNIQUE (torneo_id, indice)
);

-- Teams of the phase by seeding (the first is the best).
CREATE TABLE fase_participantes (
    fase_id    INTEGER NOT NULL REFERENCES fases (id) ON DELETE CASCADE,
    orden      INTEGER NOT NULL,
    equipo_id  INTEGER NOT NULL REFERENCES equipos (id) ON DELETE CASCADE,
    PRIMARY KEY (fase_id, orden)
);

-- Teams of each group (0 = A, 1 = B...).
CREATE TABLE fase_grupos (
    fase_id    INTEGER NOT NULL REFERENCES fases (id) ON DELETE CASCADE,
    grupo      INTEGER NOT NULL,
    orden      INTEGER NOT NULL,
    equipo_id  INTEGER NOT NULL REFERENCES equipos (id) ON DELETE CASCADE,
    PRIMARY KEY (fase_id, grupo, orden)
);

-- Bracket order in the first round; no team = bye.
CREATE TABLE fase_cuadro (
    fase_id    INTEGER NOT NULL REFERENCES fases (id) ON DELETE CASCADE,
    orden      INTEGER NOT NULL,
    equipo_id  INTEGER REFERENCES equipos (id) ON DELETE CASCADE,
    PRIMARY KEY (fase_id, orden)
);

-- ---------------------------------------------------------------- matches
CREATE TABLE partidos (
    id                    SERIAL PRIMARY KEY,
    torneo_id             INTEGER      NOT NULL REFERENCES torneos (id) ON DELETE CASCADE,
    numero                INTEGER      NOT NULL,
    fase_id               INTEGER      NOT NULL REFERENCES fases (id) ON DELETE CASCADE,
    local_id              INTEGER      NOT NULL REFERENCES equipos (id),
    visitante_id          INTEGER      NOT NULL REFERENCES equipos (id),
    -- position in the fixture
    paso                  INTEGER      NOT NULL DEFAULT 0,
    grupo                 VARCHAR(5)   NOT NULL DEFAULT '',
    ronda                 INTEGER      NOT NULL DEFAULT 0,
    nombre_ronda          VARCHAR(80)  NOT NULL DEFAULT '',
    serie                 VARCHAR(60)  NOT NULL DEFAULT '',
    pierna                INTEGER      NOT NULL DEFAULT 0,
    llave                 VARCHAR(40)  NOT NULL DEFAULT '',
    eliminatorio          BOOLEAN      NOT NULL DEFAULT FALSE,
    -- pre-match data
    fecha                 DATE,
    hora                  TIME,
    sede                  VARCHAR(200) NOT NULL DEFAULT '',
    observaciones         TEXT         NOT NULL DEFAULT '',
    formacion_local       VARCHAR(15),
    formacion_visitante   VARCHAR(15),
    -- result
    estado                VARCHAR(12)  NOT NULL DEFAULT 'PENDIENTE'
                              CHECK (estado IN ('PENDIENTE', 'EN_JUEGO', 'JUGADO', 'APLAZADO', 'SUSPENDIDO')),
    walkover              BOOLEAN      NOT NULL DEFAULT FALSE,   -- won by walkover: not played
    goles_local           INTEGER      NOT NULL DEFAULT 0 CHECK (goles_local >= 0),
    goles_visitante       INTEGER      NOT NULL DEFAULT 0 CHECK (goles_visitante >= 0),
    penales_local         INTEGER      CHECK (penales_local >= 0),
    penales_visitante     INTEGER      CHECK (penales_visitante >= 0),
    amarillas_local       INTEGER      NOT NULL DEFAULT 0,
    rojas_local           INTEGER      NOT NULL DEFAULT 0,
    amarillas_visitante   INTEGER      NOT NULL DEFAULT 0,
    rojas_visitante       INTEGER      NOT NULL DEFAULT 0,
    -- public vote
    finalizado_en         TIMESTAMP WITH TIME ZONE,
    horas_votacion        INTEGER      NOT NULL DEFAULT 6 CHECK (horas_votacion BETWEEN 1 AND 720),
    votacion_cerrada_en   TIMESTAMP WITH TIME ZONE,
    UNIQUE (torneo_id, numero),
    CHECK (local_id <> visitante_id)
);
CREATE INDEX partidos_fase ON partidos (fase_id);
CREATE INDEX partidos_local ON partidos (local_id, fecha DESC);
CREATE INDEX partidos_visitante ON partidos (visitante_id, fecha DESC);
CREATE INDEX partidos_votacion ON partidos (finalizado_en) WHERE estado = 'JUGADO' AND votacion_cerrada_en IS NULL;

-- Starting eleven (titular) and substitutes of each team in the match.
CREATE TABLE alineaciones (
    partido_id  INTEGER NOT NULL REFERENCES partidos (id) ON DELETE CASCADE,
    jugador_id  INTEGER NOT NULL REFERENCES jugadores (id) ON DELETE CASCADE,
    equipo_id   INTEGER NOT NULL REFERENCES equipos (id) ON DELETE CASCADE,
    titular     BOOLEAN NOT NULL,
    orden       INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (partido_id, jugador_id)
);
CREATE INDEX alineaciones_equipo ON alineaciones (equipo_id, partido_id) WHERE titular;

-- Match events. The second player is the assistant (GOL) or the player coming on (CAMBIO).
-- Name and shirt number are those of the match day: they do not change if the player is edited later.
CREATE TABLE eventos_partido (
    id                         SERIAL PRIMARY KEY,
    partido_id                 INTEGER      NOT NULL REFERENCES partidos (id) ON DELETE CASCADE,
    tipo                       VARCHAR(10)  NOT NULL CHECK (tipo IN ('GOL', 'AUTOGOL', 'AMARILLA', 'ROJA', 'CAMBIO')),
    orden                      INTEGER      NOT NULL,
    minuto                     INTEGER      CHECK (minuto BETWEEN 1 AND 130),
    equipo_id                  INTEGER      NOT NULL REFERENCES equipos (id),   -- team credited with the goal, for goals
    jugador_id                 INTEGER      NOT NULL REFERENCES jugadores (id), -- scorer, booked player or player going off
    jugador_nombre             VARCHAR(200) NOT NULL DEFAULT '',
    jugador_dorsal             INTEGER      NOT NULL DEFAULT 0,
    segundo_jugador_id         INTEGER      REFERENCES jugadores (id),
    segundo_jugador_nombre     VARCHAR(200) NOT NULL DEFAULT '',
    segundo_jugador_dorsal     INTEGER      NOT NULL DEFAULT 0,
    fechas_suspension          INTEGER      NOT NULL DEFAULT 0 CHECK (fechas_suspension >= 0),
    CHECK (tipo <> 'CAMBIO' OR segundo_jugador_id IS NOT NULL),
    CHECK (tipo IN ('GOL', 'CAMBIO') OR segundo_jugador_id IS NULL)
);
CREATE INDEX eventos_partido_partido ON eventos_partido (partido_id);
CREATE INDEX eventos_partido_jugador ON eventos_partido (jugador_id, tipo);

-- ---------------------------------------------------------------- votes and ratings
-- One vote per player from each device. usuario_id is reserved for votes tied to an account.
CREATE TABLE votos_publico (
    id           SERIAL PRIMARY KEY,
    partido_id   INTEGER     NOT NULL REFERENCES partidos (id) ON DELETE CASCADE,
    jugador_id   INTEGER     NOT NULL REFERENCES jugadores (id) ON DELETE CASCADE,
    usuario_id   INTEGER     REFERENCES usuarios (id) ON DELETE SET NULL,
    dispositivo  VARCHAR(64) NOT NULL,
    valor        INTEGER     NOT NULL CHECK (valor BETWEEN 1 AND 10),
    fecha        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (partido_id, jugador_id, dispositivo)
);

-- Latest rating computed by the program (system + public) for each player.
CREATE TABLE calificaciones_partido (
    partido_id        INTEGER      NOT NULL REFERENCES partidos (id) ON DELETE CASCADE,
    jugador_id        INTEGER      NOT NULL REFERENCES jugadores (id) ON DELETE CASCADE,
    nota_sistema      NUMERIC(3,1) NOT NULL CHECK (nota_sistema BETWEEN 1 AND 10),
    votos             INTEGER      NOT NULL DEFAULT 0,
    promedio_publico  NUMERIC(3,1),
    nota_final        NUMERIC(3,1) NOT NULL CHECK (nota_final BETWEEN 1 AND 10),
    es_mvp            BOOLEAN      NOT NULL DEFAULT FALSE,
    actualizado_en    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (partido_id, jugador_id)
);
CREATE INDEX calificaciones_jugador ON calificaciones_partido (jugador_id);
CREATE UNIQUE INDEX calificaciones_un_mvp ON calificaciones_partido (partido_id) WHERE es_mvp;

-- ---------------------------------------------------------------- images
-- Player photos, team crests and news photos: the name is the one stored in jugadores.foto, equipos.escudo
-- and noticias.imagen_ruta. Kept in the database (not in datos/imagenes) so every computer can see them.
CREATE TABLE imagenes (
    nombre  VARCHAR(80) PRIMARY KEY,
    datos   BYTEA       NOT NULL,
    creada  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- ---------------------------------------------------------------- news
-- Each news item belongs to a championship (torneo_id); news created before multiple championships may have none.
CREATE TABLE noticias (
    id           SERIAL PRIMARY KEY,
    torneo_id    INTEGER      REFERENCES torneos (id) ON DELETE CASCADE,
    titulo       VARCHAR(120) NOT NULL,
    cuerpo       VARCHAR(4000) NOT NULL,
    autor        VARCHAR(80)  NOT NULL,
    rol_autor    VARCHAR(10)  NOT NULL CHECK (rol_autor IN ('ADMIN', 'VISITANTE')),  -- ADMIN = organizer; VISITANTE = fan
    usuario_id   INTEGER      REFERENCES usuarios (id) ON DELETE SET NULL,
    fecha        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    imagen_ruta  VARCHAR(255),
    aprobado     BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX noticias_aprobado_fecha ON noticias (aprobado, fecha DESC, id DESC);
CREATE INDEX noticias_torneo ON noticias (torneo_id);
CREATE INDEX noticias_imagen ON noticias (imagen_ruta) WHERE imagen_ruta IS NOT NULL;

CREATE TABLE comentarios (
    id          SERIAL PRIMARY KEY,
    noticia_id  INTEGER      NOT NULL REFERENCES noticias (id) ON DELETE CASCADE,
    usuario_id  INTEGER      REFERENCES usuarios (id) ON DELETE SET NULL,
    autor       VARCHAR(120) NOT NULL,
    texto       TEXT         NOT NULL,
    fecha       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX comentarios_noticia ON comentarios (noticia_id, id);

-- ---------------------------------------------------------------- query views
-- Standings by phase and group (order: points, goal difference and goals for;
-- the program applies the remaining tie-breakers).
CREATE VIEW v_tabla_posiciones AS
WITH resultados AS (
    SELECT p.torneo_id, p.fase_id, p.grupo, p.local_id AS equipo_id, p.goles_local AS gf, p.goles_visitante AS gc
      FROM partidos p WHERE p.estado = 'JUGADO'
    UNION ALL
    SELECT p.torneo_id, p.fase_id, p.grupo, p.visitante_id, p.goles_visitante, p.goles_local
      FROM partidos p WHERE p.estado = 'JUGADO'
)
SELECT t.id AS torneo_id, f.indice AS fase, f.nombre AS nombre_fase, r.grupo, e.id AS equipo_id, e.numero AS equipo_numero, e.nombre AS equipo,
       COUNT(*)                                        AS pj,
       COUNT(*) FILTER (WHERE r.gf > r.gc)             AS pg,
       COUNT(*) FILTER (WHERE r.gf = r.gc)             AS pe,
       COUNT(*) FILTER (WHERE r.gf < r.gc)             AS pp,
       SUM(r.gf)                                       AS gf,
       SUM(r.gc)                                       AS gc,
       SUM(r.gf - r.gc)                                AS dg,
       COUNT(*) FILTER (WHERE r.gf > r.gc) * t.puntos_victoria
         + COUNT(*) FILTER (WHERE r.gf = r.gc) * t.puntos_empate AS pts
  FROM resultados r
  JOIN torneos t ON t.id = r.torneo_id
  JOIN fases f   ON f.id = r.fase_id
  JOIN equipos e ON e.id = r.equipo_id
 GROUP BY t.id, f.indice, f.nombre, r.grupo, e.id;

-- Starters of each team's last played (or live) match with a recorded line-up.
CREATE VIEW v_ultima_alineacion AS
WITH ultimo AS (
    SELECT DISTINCT ON (a.equipo_id) a.equipo_id, p.id AS partido_id, p.numero AS partido_numero, p.fecha,
           CASE WHEN p.local_id = a.equipo_id THEN p.formacion_local ELSE p.formacion_visitante END AS formacion
      FROM alineaciones a
      JOIN partidos p ON p.id = a.partido_id
     WHERE a.titular AND p.estado IN ('JUGADO', 'EN_JUEGO')
     ORDER BY a.equipo_id, p.fecha DESC NULLS LAST, p.numero DESC
)
SELECT u.equipo_id, u.partido_id, u.partido_numero, u.fecha, u.formacion, j.id AS jugador_id, j.numero AS jugador_numero,
       j.dorsal, j.nombre, j.posicion, j.activo, a.orden
  FROM ultimo u
  JOIN alineaciones a ON a.partido_id = u.partido_id AND a.equipo_id = u.equipo_id AND a.titular
  JOIN jugadores j    ON j.id = a.jugador_id;

-- Matches of the active championship the public can rate right now.
CREATE VIEW v_votaciones_activas AS
SELECT p.id AS partido_id, p.torneo_id, p.numero AS partido_numero, l.nombre AS local, v.nombre AS visitante,
       p.goles_local, p.goles_visitante, p.horas_votacion,
       p.finalizado_en + make_interval(hours => p.horas_votacion) AS cierra_en,
       (SELECT COUNT(*) FROM votos_publico x WHERE x.partido_id = p.id) AS votos
  FROM partidos p
  JOIN torneos t ON t.id = p.torneo_id AND t.situacion = 'ACTUAL'
  JOIN equipos l ON l.id = p.local_id
  JOIN equipos v ON v.id = p.visitante_id
 WHERE p.estado = 'JUGADO'
   AND p.votacion_cerrada_en IS NULL
   AND p.finalizado_en <= CURRENT_TIMESTAMP
   AND p.finalizado_en + make_interval(hours => p.horas_votacion) > CURRENT_TIMESTAMP
   AND NOT p.walkover
   AND (EXISTS (SELECT 1 FROM alineaciones a WHERE a.partido_id = p.id AND a.titular)
        OR EXISTS (SELECT 1 FROM eventos_partido e WHERE e.partido_id = p.id));

-- Final rating of each player per match, ready to read.
CREATE VIEW v_calificaciones AS
SELECT p.torneo_id, p.id AS partido_id, p.numero AS partido_numero, e.nombre AS equipo, j.numero AS jugador_numero,
       j.dorsal, j.nombre AS jugador, c.nota_sistema, c.promedio_publico, c.votos, c.nota_final, c.es_mvp
  FROM calificaciones_partido c
  JOIN partidos p  ON p.id = c.partido_id
  JOIN jugadores j ON j.id = c.jugador_id
  JOIN equipos e   ON e.id = j.equipo_id;

COMMIT;
