package alphasport.persistence.postgres;

import alphasport.persistence.PersistenciaException;
import java.util.List;

/**
 * Read-only queries over the views defined in {@code schema.sql}. Teams and matches are identified by the
 * number they use inside an active championship, which is identified by its code.
 */
public class ConsultasDAO {

    /**
     * Row of {@code v_tabla_posiciones}: points, goal difference and goals, without the other tie-breakers.
     *
     * @param grupo  group letter, or empty for a single table
     * @param equipo team number
     * @param nombre team name
     * @param pj     matches played
     * @param pg     matches won
     * @param pe     matches drawn
     * @param pp     matches lost
     * @param gf     goals for
     * @param gc     goals against
     * @param dg     goal difference
     * @param pts    points
     */
    public record Posicion(String grupo, int equipo, String nombre, int pj, int pg, int pe, int pp, int gf, int gc, int dg, int pts) {
    }

    /**
     * Starting player of the team's last match.
     *
     * @param partido   match number
     * @param jugador   player number
     * @param dorsal    shirt number
     * @param nombre    player name
     * @param posicion  playing position
     * @param formacion team formation, or empty
     */
    public record Titular(int partido, int jugador, int dorsal, String nombre, String posicion, String formacion) {
    }

    /**
     * Match the public can rate right now.
     *
     * @param partido   match number
     * @param local     home team name
     * @param visitante away team name
     * @param cierraEn  closing time in milliseconds since 1970
     * @param votos     votes received so far
     */
    public record VotacionActiva(int partido, String local, String visitante, long cierraEn, int votos) {
    }

    /**
     * Rating of a player in a match.
     *
     * @param jugador   player number
     * @param sistema   rating computed by the system
     * @param publico   average public vote, or {@code null} without votes
     * @param votos     number of public votes
     * @param notaFinal final rating
     * @param mvp       whether the player was the match MVP
     */
    public record Nota(int jugador, double sistema, Double publico, int votos, double notaFinal, boolean mvp) {
    }

    // Several championships can be active at once, so every query filters by code.
    private static final String DEL_CAMPEONATO = "torneo_id = (SELECT id FROM torneos WHERE codigo = ? AND situacion = 'ACTUAL')";

    private final ConexionDB conexion;

    /**
     * Creates the queries on the given connection.
     *
     * @param conexion database connection
     */
    public ConsultasDAO(ConexionDB conexion) {
        this.conexion = conexion;
    }

    /**
     * Returns the standings of a phase, ordered by group, points, goal difference and goals for.
     *
     * @param campeonato championship code
     * @param fase       phase index
     * @return the rows of the standings
     * @throws PersistenciaException if the query fails
     */
    public List<Posicion> tablaPosiciones(String campeonato, int fase) throws PersistenciaException {
        return conexion.ejecutar(con -> Sql.listar(con, "SELECT * FROM v_tabla_posiciones WHERE " + DEL_CAMPEONATO
                + " AND fase = ? ORDER BY grupo, pts DESC, dg DESC, gf DESC, equipo", rs -> new Posicion(rs.getString("grupo"), rs.getInt("equipo_numero"),
                rs.getString("equipo"), rs.getInt("pj"), rs.getInt("pg"), rs.getInt("pe"), rs.getInt("pp"), rs.getInt("gf"), rs.getInt("gc"),
                rs.getInt("dg"), rs.getInt("pts")), campeonato, fase));
    }

    /**
     * Returns the starting eleven of the team's last played match, in the order it was chosen.
     *
     * @param campeonato championship code
     * @param equipo     team number
     * @return the starting players, or an empty list if the team has not played
     * @throws PersistenciaException if the query fails
     */
    public List<Titular> ultimaAlineacion(String campeonato, int equipo) throws PersistenciaException {
        return conexion.ejecutar(con -> Sql.listar(con, """
                SELECT u.* FROM v_ultima_alineacion u
                 WHERE u.equipo_id = (SELECT e.id FROM equipos e JOIN torneos t ON t.id = e.torneo_id
                                       WHERE t.codigo = ? AND t.situacion = 'ACTUAL' AND e.numero = ?)
                 ORDER BY u.orden""", rs -> new Titular(rs.getInt("partido_numero"), rs.getInt("jugador_numero"), rs.getInt("dorsal"),
                rs.getString("nombre"), rs.getString("posicion"), Sql.texto(rs.getString("formacion"))), campeonato, equipo));
    }

    /**
     * Returns the matches whose public vote is open, the ones closing first at the top.
     *
     * @param campeonato championship code
     * @return the open votes
     * @throws PersistenciaException if the query fails
     */
    public List<VotacionActiva> votacionesActivas(String campeonato) throws PersistenciaException {
        return conexion.ejecutar(con -> Sql.listar(con, "SELECT * FROM v_votaciones_activas WHERE " + DEL_CAMPEONATO + " ORDER BY cierra_en, partido_numero",
                rs -> new VotacionActiva(rs.getInt("partido_numero"), rs.getString("local"), rs.getString("visitante"), Sql.ms(rs, "cierra_en"), rs.getInt("votos")),
                campeonato));
    }

    /**
     * Returns the player ratings of a match, best first.
     *
     * @param campeonato championship code
     * @param partido    match number
     * @return the ratings
     * @throws PersistenciaException if the query fails
     */
    public List<Nota> notas(String campeonato, int partido) throws PersistenciaException {
        return conexion.ejecutar(con -> Sql.listar(con, "SELECT * FROM v_calificaciones WHERE " + DEL_CAMPEONATO + " AND partido_numero = ? ORDER BY nota_final DESC, dorsal",
                rs -> new Nota(rs.getInt("jugador_numero"), rs.getDouble("nota_sistema"),
                        rs.getBigDecimal("promedio_publico") == null ? null : rs.getDouble("promedio_publico"),
                        rs.getInt("votos"), rs.getDouble("nota_final"), rs.getBoolean("es_mvp")), campeonato, partido));
    }
}
