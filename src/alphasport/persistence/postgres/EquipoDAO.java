package alphasport.persistence.postgres;

import alphasport.model.DirectorTecnico;
import alphasport.model.Equipo;
import alphasport.model.Jugador;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Data access for the {@code equipos}, {@code directores_tecnicos} and {@code jugadores} tables. Each player
 * row points to a {@code personas} row, the same person across seasons.
 */
final class EquipoDAO {

    /**
     * Maps each team number of a tournament to its database id.
     *
     * @param con      open connection
     * @param idTorneo database id of the tournament
     * @return team number to team id
     * @throws SQLException if the query fails
     */
    Map<Integer, Integer> ids(Connection con, int idTorneo) throws SQLException {
        return Sql.mapa(con, "SELECT numero, id FROM equipos WHERE torneo_id = ?", idTorneo);
    }

    /**
     * Maps each player number of a tournament, active or not, to its database id.
     *
     * @param con      open connection
     * @param idTorneo database id of the tournament
     * @return player number to player id
     * @throws SQLException if the query fails
     */
    Map<Integer, Integer> idsJugadores(Connection con, int idTorneo) throws SQLException {
        return Sql.mapa(con, "SELECT numero, id FROM jugadores WHERE torneo_id = ?", idTorneo);
    }

    /**
     * Deletes a team.
     *
     * @param con      open connection
     * @param idEquipo database id of the team
     * @throws SQLException if the statement fails
     */
    void eliminar(Connection con, int idEquipo) throws SQLException {
        Sql.cambiar(con, "DELETE FROM equipos WHERE id = ?", idEquipo);
    }

    /**
     * Inserts or updates a team with its coach and squad.
     *
     * @param con        open connection
     * @param idTorneo   database id of the tournament
     * @param e          team to store
     * @param orden      position of the team in the list
     * @param idDivision database id of the team's division
     * @throws SQLException if a statement fails
     */
    void guardar(Connection con, int idTorneo, Equipo e, int orden, int idDivision) throws SQLException {
        int id = Sql.insertar(con, """
                INSERT INTO equipos (torneo_id, numero, nombre, estadio, escudo_ruta, division_id, retirado, orden)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (torneo_id, numero) DO UPDATE SET nombre = EXCLUDED.nombre, estadio = EXCLUDED.estadio,
                    escudo_ruta = EXCLUDED.escudo_ruta, division_id = EXCLUDED.division_id, retirado = EXCLUDED.retirado, orden = EXCLUDED.orden
                RETURNING id""",
                idTorneo, e.getId(), e.getNombreEquipo(), Sql.texto(e.getEstadio()), Sql.nulo(e.getEscudo()), idDivision, e.isRetirado(), orden);
        guardarTecnico(con, id, e.getDirectorTecnico());
        // Players no longer in the squad stay as inactive rows because their goals, cards and votes refer to them.
        Sql.cambiar(con, "UPDATE jugadores SET activo = FALSE WHERE equipo_id = ? AND activo", id);
        int posicion = 0;
        for (Jugador j : e.getJugadores()) {
            guardarJugador(con, idTorneo, id, j, posicion++);
        }
    }

    private void guardarTecnico(Connection con, int idEquipo, DirectorTecnico dt) throws SQLException {
        if (dt == null) {
            Sql.cambiar(con, "DELETE FROM directores_tecnicos WHERE equipo_id = ?", idEquipo);
            return;
        }
        Sql.cambiar(con, """
                INSERT INTO directores_tecnicos (equipo_id, nombre, documento, nacionalidad) VALUES (?, ?, ?, ?)
                ON CONFLICT (equipo_id) DO UPDATE SET nombre = EXCLUDED.nombre, documento = EXCLUDED.documento, nacionalidad = EXCLUDED.nacionalidad""",
                idEquipo, Sql.texto(dt.getNombre()), Sql.texto(dt.getDocumento()), Sql.texto(dt.getNacionalidad()));
    }

    /**
     * Upserts the person by its code and the player row of this season; {@code es_capitan} is left untouched
     * because the program does not edit it.
     */
    private void guardarJugador(Connection con, int idTorneo, int idEquipo, Jugador j, int orden) throws SQLException {
        int persona = Sql.insertar(con, """
                INSERT INTO personas (codigo, nombre, documento) VALUES (CAST(? AS uuid), ?, ?)
                ON CONFLICT (codigo) DO UPDATE SET nombre = EXCLUDED.nombre, documento = EXCLUDED.documento
                RETURNING id""", j.getCodigoPersona(), Sql.texto(j.getNombre()), Sql.texto(j.getDocumento()));
        Sql.cambiar(con, """
                INSERT INTO jugadores (torneo_id, equipo_id, persona_id, numero, nombre, documento, dorsal, posicion, foto_ruta, activo, orden)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE, ?)
                ON CONFLICT (torneo_id, numero) DO UPDATE SET equipo_id = EXCLUDED.equipo_id, persona_id = EXCLUDED.persona_id,
                    nombre = EXCLUDED.nombre, documento = EXCLUDED.documento, dorsal = EXCLUDED.dorsal, posicion = EXCLUDED.posicion,
                    foto_ruta = EXCLUDED.foto_ruta, activo = TRUE, orden = EXCLUDED.orden""",
                idTorneo, idEquipo, persona, j.getId(), Sql.texto(j.getNombre()), Sql.texto(j.getDocumento()), j.getDorsal(),
                Sql.texto(j.getPosicion()), Sql.nulo(j.getFoto()), orden);
    }

    /**
     * Creates an inactive player for someone who appears in a match but is no longer in the squad, as happens
     * with data migrated from the old files.
     *
     * @param con      open connection
     * @param idTorneo database id of the tournament
     * @param idEquipo database id of the team
     * @param numero   player number inside the tournament
     * @param nombre   name recorded by the match; {@code Jugador retirado} if blank
     * @param dorsal   shirt number, clamped to 0..99
     * @return the database id of the new player
     * @throws SQLException if a statement fails
     */
    int crearInactivo(Connection con, int idTorneo, int idEquipo, int numero, String nombre, int dorsal) throws SQLException {
        String limpio = nombre == null || nombre.isBlank() ? "Jugador retirado" : nombre;
        int persona = Sql.insertar(con, "INSERT INTO personas (codigo, nombre) VALUES (gen_random_uuid(), ?) RETURNING id", limpio);
        return Sql.insertar(con, """
                INSERT INTO jugadores (torneo_id, equipo_id, persona_id, numero, nombre, dorsal, activo) VALUES (?, ?, ?, ?, ?, ?, FALSE) RETURNING id""",
                idTorneo, idEquipo, persona, numero, limpio, Math.max(0, Math.min(99, dorsal)));
    }

    /**
     * Reads the teams of a tournament with their coach and active squad.
     *
     * @param con      open connection
     * @param idTorneo database id of the tournament
     * @return the teams in list order
     * @throws SQLException if a query fails
     */
    List<Equipo> listar(Connection con, int idTorneo) throws SQLException {
        Map<Integer, Equipo> porId = new HashMap<>();
        List<Equipo> equipos = Sql.listar(con, """
                SELECT e.id, e.numero, e.nombre, e.estadio, e.escudo_ruta, e.retirado, d.indice AS division,
                       dt.equipo_id IS NOT NULL AS tiene_dt, dt.nombre AS dt_nombre, dt.documento AS dt_documento, dt.nacionalidad AS dt_nacionalidad
                  FROM equipos e
                  JOIN divisiones d ON d.id = e.division_id
                  LEFT JOIN directores_tecnicos dt ON dt.equipo_id = e.id
                 WHERE e.torneo_id = ? ORDER BY e.orden, e.numero""", rs -> {
            Equipo e = new Equipo(rs.getInt("numero"), rs.getString("nombre"));
            e.setEstadio(rs.getString("estadio"));
            e.setEscudo(Sql.texto(rs.getString("escudo_ruta")));
            e.setRetirado(rs.getBoolean("retirado"));
            e.setDivision(rs.getInt("division"));
            if (rs.getBoolean("tiene_dt")) {
                e.setDirectorTecnico(new DirectorTecnico(rs.getString("dt_nombre"), rs.getString("dt_documento"), rs.getString("dt_nacionalidad")));
            }
            porId.put(rs.getInt("id"), e);
            return e;
        }, idTorneo);
        Sql.listar(con, """
                SELECT j.equipo_id, j.numero, j.nombre, j.documento, j.dorsal, j.posicion, j.foto_ruta, p.codigo::text AS persona
                  FROM jugadores j JOIN personas p ON p.id = j.persona_id
                 WHERE j.torneo_id = ? AND j.activo ORDER BY j.equipo_id, j.orden, j.numero""", rs -> {
            Jugador j = new Jugador(rs.getString("nombre"), rs.getString("documento"), rs.getInt("dorsal"), rs.getString("posicion"));
            j.setId(rs.getInt("numero"));
            j.setCodigoPersona(rs.getString("persona"));
            j.setFoto(Sql.texto(rs.getString("foto_ruta")));
            return porId.get(rs.getInt("equipo_id")).getJugadores().add(j);
        }, idTorneo);
        return new ArrayList<>(equipos);
    }
}
