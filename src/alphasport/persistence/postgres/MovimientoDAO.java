package alphasport.persistence.postgres;

import alphasport.model.MovimientoDivision;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/**
 * Data access for the {@code movimientos_division} table: the promotions and relegations each season started
 * with. Rows point to the team by its database id, so the record follows the team even if it is renamed.
 */
final class MovimientoDAO {

    /**
     * Replaces the division movements of a tournament; they are few and rarely change.
     *
     * @param con         open connection
     * @param idTorneo    database id of the tournament
     * @param movimientos movements to store
     * @param idsEquipos  team number to database id; movements of unknown teams are skipped
     * @throws SQLException if a statement fails
     */
    void guardar(Connection con, int idTorneo, List<MovimientoDivision> movimientos, Map<Integer, Integer> idsEquipos) throws SQLException {
        Sql.cambiar(con, "DELETE FROM movimientos_division WHERE torneo_id = ?", idTorneo);
        for (MovimientoDivision m : movimientos) {
            Integer idEquipo = idsEquipos.get(m.idEquipo());
            if (idEquipo != null) {
                Sql.cambiar(con, """
                        INSERT INTO movimientos_division (torneo_id, equipo_id, division_anterior, division_nueva, puesto, temporada_anterior)
                        VALUES (?, ?, ?, ?, ?, ?)""",
                        idTorneo, idEquipo, m.divisionAnterior(), m.divisionNueva(), m.puesto(), m.temporadaAnterior());
            }
        }
    }

    /**
     * Lists the division movements of a tournament.
     *
     * @param con      open connection
     * @param idTorneo database id of the tournament
     * @return the stored movements
     * @throws SQLException if the query fails
     */
    List<MovimientoDivision> listar(Connection con, int idTorneo) throws SQLException {
        return Sql.listar(con, """
                SELECT e.numero, e.nombre, m.division_anterior, m.division_nueva, m.puesto, m.temporada_anterior
                  FROM movimientos_division m JOIN equipos e ON e.id = m.equipo_id
                 WHERE m.torneo_id = ? ORDER BY m.division_nueva, m.id""",
                rs -> new MovimientoDivision(rs.getInt(1), rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getString(6)), idTorneo);
    }
}
