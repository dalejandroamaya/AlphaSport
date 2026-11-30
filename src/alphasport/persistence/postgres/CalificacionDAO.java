package alphasport.persistence.postgres;

import alphasport.persistence.NotaJugador;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

/**
 * Data access for the {@code calificaciones_partido} table: the latest rating computed for each player of a
 * match.
 */
final class CalificacionDAO {

    /**
     * Replaces the ratings of a match; an empty list removes them. Does nothing if the match does not exist.
     *
     * @param con           open connection
     * @param idTorneo      database id of the tournament
     * @param numeroPartido match number inside the tournament
     * @param notas         ratings to store
     * @throws SQLException if a statement fails
     */
    void reemplazar(Connection con, int idTorneo, int numeroPartido, List<NotaJugador> notas) throws SQLException {
        Integer idPartido = Sql.uno(con, "SELECT id FROM partidos WHERE torneo_id = ? AND numero = ?", rs -> rs.getInt(1), idTorneo, numeroPartido);
        if (idPartido == null) {
            return;
        }
        Sql.cambiar(con, "DELETE FROM calificaciones_partido WHERE partido_id = ?", idPartido);
        try (PreparedStatement ps = con.prepareStatement("""
                INSERT INTO calificaciones_partido (partido_id, jugador_id, nota_sistema, votos, promedio_publico, nota_final, es_mvp)
                SELECT ?, j.id, ?, ?, ?, ?, ? FROM jugadores j WHERE j.torneo_id = ? AND j.numero = ?""")) {
            for (NotaJugador n : notas) {
                ps.setInt(1, idPartido);
                ps.setBigDecimal(2, BigDecimal.valueOf(n.notaSistema()));
                ps.setInt(3, n.votos());
                ps.setBigDecimal(4, n.votos() == 0 ? null : BigDecimal.valueOf(n.promedioPublico()));
                ps.setBigDecimal(5, BigDecimal.valueOf(n.notaFinal()));
                ps.setBoolean(6, n.mvp());
                ps.setInt(7, idTorneo);
                ps.setInt(8, n.idJugador());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
