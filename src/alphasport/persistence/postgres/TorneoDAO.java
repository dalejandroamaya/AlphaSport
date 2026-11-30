package alphasport.persistence.postgres;

import alphasport.model.Campeonato;
import alphasport.model.ConfiguracionTorneo;
import alphasport.model.CriterioDesempate;
import alphasport.model.Equipo;
import alphasport.model.TipoFormato;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Data access for the {@code torneos}, {@code torneo_criterios} and {@code divisiones} tables: the tournament
 * header with its rules, its optimistic version and its status ({@link #ACTUAL} or {@link #ARCHIVADO}).
 */
final class TorneoDAO {

    /** Status of an active championship. */
    static final String ACTUAL = "ACTUAL";
    /** Status of a championship stored in the history. */
    static final String ARCHIVADO = "ARCHIVADO";

    /**
     * Header of a tournament row, enough to know what exists and whether it changed.
     *
     * @param id      database id
     * @param version optimistic version, incremented on every save
     * @param codigo  championship code
     */
    record Cabecera(int id, int version, String codigo) {
    }

    /**
     * Active championship with its organizer.
     *
     * @param codigo      championship code
     * @param propietario owner user id, or {@code 0} without owner
     * @param organizador owner name, or {@code null} without owner
     */
    record Activo(String codigo, int propietario, String organizador) {
    }

    /**
     * Lists every active tournament, oldest first.
     *
     * @param con open connection
     * @return the headers of the active tournaments
     * @throws SQLException if the query fails
     */
    List<Cabecera> actuales(Connection con) throws SQLException {
        return Sql.listar(con, "SELECT id, version, codigo FROM torneos WHERE situacion = 'ACTUAL' ORDER BY id",
                rs -> new Cabecera(rs.getInt(1), rs.getInt(2), rs.getString(3)));
    }

    /**
     * Finds the active tournament with the given code.
     *
     * @param con    open connection
     * @param codigo championship code
     * @return its header, or {@code null} if it is not active
     * @throws SQLException if the query fails
     */
    Cabecera actual(Connection con, String codigo) throws SQLException {
        return Sql.uno(con, "SELECT id, version, codigo FROM torneos WHERE codigo = ? AND situacion = 'ACTUAL'",
                rs -> new Cabecera(rs.getInt(1), rs.getInt(2), rs.getString(3)), codigo);
    }

    /**
     * Lists the active championships with the name of their organizer, including those without owner.
     *
     * @param con open connection
     * @return the active championships, oldest first
     * @throws SQLException if the query fails
     */
    List<Activo> activos(Connection con) throws SQLException {
        return Sql.listar(con, """
                SELECT t.codigo, t.propietario_id, u.nombre
                  FROM torneos t LEFT JOIN usuarios u ON u.id = t.propietario_id
                 WHERE t.situacion = 'ACTUAL'
                 ORDER BY t.id""", rs -> new Activo(rs.getString(1), rs.getInt(2), rs.getString(3)));
    }

    /**
     * Assigns an ownerless championship, and its history copy if any, to an organizer. The update requires the
     * row to still have no owner, so when two organizers try at once only the first succeeds.
     *
     * @param con         open connection
     * @param codigo      championship code
     * @param propietario user id of the organizer
     * @return {@code true} if the championship was taken
     * @throws SQLException if a statement fails
     */
    boolean tomar(Connection con, String codigo, int propietario) throws SQLException {
        int tomados = Sql.cambiar(con, """
                UPDATE torneos SET propietario_id = ?, version = version + 1, actualizado_en = CURRENT_TIMESTAMP
                 WHERE codigo = ? AND situacion = 'ACTUAL' AND propietario_id IS NULL""", propietario, codigo);
        if (tomados == 1) {
            Sql.cambiar(con, "UPDATE torneos SET propietario_id = ? WHERE codigo = ? AND situacion = 'ARCHIVADO' AND propietario_id IS NULL",
                    propietario, codigo);
        }
        return tomados == 1;
    }

    /**
     * Moves the news of one tournament to another, used when a format change rebuilds the tournament with a
     * new id.
     *
     * @param con   open connection
     * @param desde database id of the old tournament
     * @param hacia database id of the new tournament
     * @throws SQLException if the statement fails
     */
    void moverNoticias(Connection con, int desde, int hacia) throws SQLException {
        Sql.cambiar(con, "UPDATE noticias SET torneo_id = ? WHERE torneo_id = ?", hacia, desde);
    }

    /**
     * Lists the archived tournaments, most recent first.
     *
     * @param con open connection
     * @return the headers of the archived tournaments
     * @throws SQLException if the query fails
     */
    List<Cabecera> archivados(Connection con) throws SQLException {
        return Sql.listar(con, "SELECT id, version, codigo FROM torneos WHERE situacion = 'ARCHIVADO' ORDER BY fecha_archivo DESC NULLS LAST, id DESC",
                rs -> new Cabecera(rs.getInt(1), rs.getInt(2), rs.getString(3)));
    }

    /**
     * Inserts a new tournament row.
     *
     * @param con       open connection
     * @param c         championship to insert
     * @param situacion {@link #ACTUAL} or {@link #ARCHIVADO}
     * @return the new database id
     * @throws SQLException if the statement fails
     */
    int insertar(Connection con, Campeonato c, String situacion) throws SQLException {
        return Sql.insertar(con, "INSERT INTO torneos (codigo, situacion, nombre, formato, propietario_id) VALUES (?, ?, ?, ?, ?) RETURNING id",
                c.getCodigo(), situacion, c.getNombreCampeonato(), c.getFormato().name(), c.getPropietario() > 0 ? c.getPropietario() : null);
    }

    /**
     * Increments the version only if nobody saved since it was read (optimistic locking).
     *
     * @param con     open connection
     * @param id      database id of the tournament
     * @param version version read earlier
     * @return {@code false} if another program saved first; nothing is changed then
     * @throws SQLException if the statement fails
     */
    boolean avanzarVersion(Connection con, int id, int version) throws SQLException {
        return Sql.cambiar(con, "UPDATE torneos SET version = version + 1, actualizado_en = CURRENT_TIMESTAMP WHERE id = ? AND version = ?", id, version) == 1;
    }

    /**
     * Moves the active tournament to the history as it is, keeping its ids, ratings and votes.
     *
     * @param con open connection
     * @param id  database id of the tournament
     * @throws SQLException if the statement fails
     */
    void archivar(Connection con, int id) throws SQLException {
        Sql.cambiar(con, """
                UPDATE torneos SET situacion = 'ARCHIVADO', fecha_archivo = COALESCE(fecha_archivo, CURRENT_DATE),
                       version = version + 1, actualizado_en = CURRENT_TIMESTAMP
                 WHERE id = ?""", id);
    }

    /**
     * Deletes the archived copy of a tournament, if there is one.
     *
     * @param con    open connection
     * @param codigo championship code
     * @throws SQLException if a statement fails
     */
    void eliminarArchivado(Connection con, String codigo) throws SQLException {
        Integer id = Sql.uno(con, "SELECT id FROM torneos WHERE codigo = ? AND situacion = 'ARCHIVADO'", rs -> rs.getInt(1), codigo);
        if (id != null) {
            eliminar(con, id);
        }
    }

    /**
     * Deletes a tournament with everything that belongs to it.
     *
     * @param con open connection
     * @param id  database id of the tournament
     * @return {@code true} if the tournament existed
     * @throws SQLException if a statement fails
     */
    boolean eliminar(Connection con, int id) throws SQLException {
        // Matches and their events reference teams and players without cascade, so they go first.
        Sql.cambiar(con, "DELETE FROM partidos WHERE torneo_id = ?", id);
        return Sql.cambiar(con, "DELETE FROM torneos WHERE id = ?", id) == 1;
    }

    /**
     * Updates the tournament data and rules, and rewrites its tie-breaker criteria. The champion is stored
     * separately by {@link #guardarCampeon}, once the teams exist.
     *
     * @param con open connection
     * @param id  database id of the tournament
     * @param c   championship with the new data
     * @throws SQLException if a statement fails
     */
    void actualizar(Connection con, int id, Campeonato c) throws SQLException {
        ConfiguracionTorneo r = c.getConfiguracion();
        Sql.cambiar(con, """
                UPDATE torneos SET nombre = ?, formato = ?, paso_actual = ?, semilla = ?, fecha_archivo = ?,
                       siguiente_equipo = ?, siguiente_partido = ?, siguiente_jugador = ?,
                       puntos_victoria = ?, puntos_empate = ?, ida_y_vuelta = ?, eliminatoria_ida_y_vuelta = ?, final_unica = ?,
                       sorteo_aleatorio = ?, tamano_grupo = ?, clasificados_por_grupo = ?, clasificados_playoff = ?, tipo_playoff = ?,
                       ventaja_deportiva = ?, rondas_suizo = ?, directos_suizo = ?, repechaje_suizo = ?, gran_final_con_reinicio = ?,
                       cantidad_divisiones = ?, ascensos = ?
                 WHERE id = ?""",
                c.getNombreCampeonato(), c.getFormato().name(), c.getPasoActual(), c.getSemilla(), Sql.fecha(c.getFechaArchivo()),
                c.getSiguienteIdEquipo(), c.getSiguienteIdPartido(), c.getSiguienteIdJugador(),
                r.getPuntosVictoria(), r.getPuntosEmpate(), r.isIdaYVuelta(), r.isEliminatoriaIdaYVuelta(), r.isFinalUnica(),
                r.isSorteoAleatorio(), r.getTamanoGrupo(), r.getClasificadosPorGrupo(), r.getClasificadosPlayoff(), Sql.texto(r.getTipoPlayoff()),
                r.isVentajaDeportiva(), r.getRondasSuizo(), r.getDirectosSuizo(), r.getRepechajeSuizo(), r.isGranFinalConReinicio(),
                r.getDivisiones(), r.getAscensos(), id);
        Sql.cambiar(con, "DELETE FROM torneo_criterios WHERE torneo_id = ?", id);
        int orden = 0;
        for (CriterioDesempate criterio : r.getCriterios()) {
            Sql.cambiar(con, "INSERT INTO torneo_criterios (torneo_id, orden, criterio) VALUES (?, ?, ?)", id, orden++, criterio.name());
        }
    }

    /**
     * Stores the champion of the tournament.
     *
     * @param con      open connection
     * @param id       database id of the tournament
     * @param idEquipo database id of the champion, or {@code null} if there is none
     * @throws SQLException if the statement fails
     */
    void guardarCampeon(Connection con, int id, Integer idEquipo) throws SQLException {
        Sql.cambiar(con, "UPDATE torneos SET campeon_id = ? WHERE id = ?", idEquipo, id);
    }

    /**
     * Creates the missing divisions: those of the tournament plus any higher division a team still belongs to.
     *
     * @param con open connection
     * @param id  database id of the tournament
     * @param c   championship with its configuration and teams
     * @return division index to division id
     * @throws SQLException if a statement fails
     */
    Map<Integer, Integer> guardarDivisiones(Connection con, int id, Campeonato c) throws SQLException {
        int cuantas = c.getConfiguracion().getDivisiones();
        for (Equipo e : c.getEquipos()) {
            cuantas = Math.max(cuantas, e.getDivision() + 1);
        }
        for (int indice = 0; indice < cuantas; indice++) {
            Sql.cambiar(con, "INSERT INTO divisiones (torneo_id, indice, nombre) VALUES (?, ?, ?) ON CONFLICT (torneo_id, indice) DO NOTHING",
                    id, indice, ConfiguracionTorneo.nombreDivision(indice));
        }
        return Sql.mapa(con, "SELECT indice, id FROM divisiones WHERE torneo_id = ?", id);
    }

    /**
     * Deletes the divisions that neither the tournament nor any team uses anymore.
     *
     * @param con open connection
     * @param id  database id of the tournament
     * @throws SQLException if the statement fails
     */
    void limpiarDivisiones(Connection con, int id) throws SQLException {
        Sql.cambiar(con, """
                DELETE FROM divisiones d USING torneos t
                 WHERE t.id = d.torneo_id AND d.torneo_id = ? AND d.indice >= t.cantidad_divisiones
                   AND NOT EXISTS (SELECT 1 FROM equipos e WHERE e.division_id = d.id)""", id);
    }

    /**
     * Reads a tournament with its rules, criteria and champion, without teams, phases or matches.
     *
     * @param con open connection
     * @param id  database id of the tournament
     * @return the championship header
     * @throws SQLException if a query fails
     */
    Campeonato leer(Connection con, int id) throws SQLException {
        Campeonato campeonato = Sql.uno(con, "SELECT * FROM torneos WHERE id = ?", rs -> {
            ConfiguracionTorneo r = new ConfiguracionTorneo();
            r.setPuntosVictoria(rs.getInt("puntos_victoria"));
            r.setPuntosEmpate(rs.getInt("puntos_empate"));
            r.setIdaYVuelta(rs.getBoolean("ida_y_vuelta"));
            r.setEliminatoriaIdaYVuelta(rs.getBoolean("eliminatoria_ida_y_vuelta"));
            r.setFinalUnica(rs.getBoolean("final_unica"));
            r.setSorteoAleatorio(rs.getBoolean("sorteo_aleatorio"));
            r.setTamanoGrupo(rs.getInt("tamano_grupo"));
            r.setClasificadosPorGrupo(rs.getInt("clasificados_por_grupo"));
            r.setClasificadosPlayoff(rs.getInt("clasificados_playoff"));
            r.setTipoPlayoff(rs.getString("tipo_playoff"));
            r.setVentajaDeportiva(rs.getBoolean("ventaja_deportiva"));
            r.setRondasSuizo(rs.getInt("rondas_suizo"));
            r.setDirectosSuizo(rs.getInt("directos_suizo"));
            r.setRepechajeSuizo(rs.getInt("repechaje_suizo"));
            r.setGranFinalConReinicio(rs.getBoolean("gran_final_con_reinicio"));
            r.setDivisiones(rs.getInt("cantidad_divisiones"));
            r.setAscensos(rs.getInt("ascensos"));
            Campeonato c = new Campeonato(rs.getString("nombre"), TipoFormato.valueOf(rs.getString("formato")), r);
            c.setCodigo(rs.getString("codigo"));
            // getInt returns 0 for NULL, which means no owner.
            c.setPropietario(rs.getInt("propietario_id"));
            c.setPasoActual(rs.getInt("paso_actual"));
            c.setSemilla(rs.getLong("semilla"));
            c.setFechaArchivo(rs.getDate("fecha_archivo") == null ? null : rs.getDate("fecha_archivo").toLocalDate().toString());
            c.setFechaCreacion(rs.getTimestamp("creado_en") == null ? null : rs.getTimestamp("creado_en").toLocalDateTime().toLocalDate().toString());
            c.restaurarContadores(rs.getInt("siguiente_equipo"), rs.getInt("siguiente_partido"), rs.getInt("siguiente_jugador"));
            return c;
        }, id);
        campeonato.getConfiguracion().setCriterios(new ArrayList<>(Sql.listar(con,
                "SELECT criterio FROM torneo_criterios WHERE torneo_id = ? ORDER BY orden", rs -> CriterioDesempate.valueOf(rs.getString(1)), id)));
        Integer campeon = Sql.uno(con, "SELECT e.numero FROM torneos t JOIN equipos e ON e.id = t.campeon_id WHERE t.id = ?", rs -> rs.getInt(1), id);
        campeonato.setIdCampeon(campeon == null ? Campeonato.SIN_CAMPEON : campeon);
        return campeonato;
    }
}
