package alphasport.persistence.postgres;

import alphasport.model.Campeonato;
import alphasport.model.Equipo;
import alphasport.model.Jugador;
import alphasport.model.Partido;
import alphasport.persistence.PersistenciaException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Writes and reads a whole {@link Campeonato} (tournament, teams, phases, matches and division movements)
 * across its tables, coordinating {@link TorneoDAO}, {@link EquipoDAO}, {@link FaseDAO}, {@link PartidoDAO}
 * and {@link MovimientoDAO}. Row ids are preserved and only changed parts are written: each team, phase and
 * match is compared with the fingerprint stored after the last save.
 */
final class CampeonatoDAO {

    /** Fingerprint of each part as it is in the database, keyed for example as {@code P12} for match 12. */
    static final class Huellas {
        private final Map<String, String> porParte = new HashMap<>();
    }

    private final TorneoDAO torneos = new TorneoDAO();
    private final EquipoDAO equipos = new EquipoDAO();
    private final FaseDAO fases = new FaseDAO();
    private final PartidoDAO partidos = new PartidoDAO(equipos);
    private final MovimientoDAO movimientos = new MovimientoDAO();

    /**
     * Returns the tournament DAO shared with the repositories.
     *
     * @return the tournament DAO
     */
    TorneoDAO torneos() {
        return torneos;
    }

    /**
     * Reads a complete championship.
     *
     * @param con      open connection
     * @param idTorneo database id of the tournament
     * @return the championship with its teams, phases, matches and movements
     * @throws SQLException if a query fails
     */
    Campeonato leer(Connection con, int idTorneo) throws SQLException {
        Campeonato c = torneos.leer(con, idTorneo);
        c.getEquipos().addAll(equipos.listar(con, idTorneo));
        c.getFases().addAll(fases.listar(con, idTorneo));
        c.getPartidos().addAll(partidos.listar(con, idTorneo));
        c.setMovimientos(movimientos.listar(con, idTorneo));
        return c;
    }

    /**
     * Writes the championship into the given tournament row, touching only the parts that changed.
     * Rows that no longer exist are deleted first (matches, then phases, then teams).
     *
     * @param con      open connection
     * @param idTorneo database id of the tournament
     * @param c        championship to write
     * @param antes    fingerprints of the last save, or empty ones to write everything
     * @return the fingerprints of what is now stored
     * @throws SQLException          if a statement fails
     * @throws PersistenciaException if a fingerprint cannot be computed
     */
    Huellas escribir(Connection con, int idTorneo, Campeonato c, Huellas antes) throws SQLException, PersistenciaException {
        numerarJugadores(c);
        Huellas ahora = huellas(c);
        quitarSobrantes(con, idTorneo, c);
        torneos.actualizar(con, idTorneo, c);

        Map<Integer, Integer> divisiones = torneos.guardarDivisiones(con, idTorneo, c);
        int orden = 0;
        for (Equipo e : c.getEquipos()) {
            if (cambio("E" + e.getId(), antes, ahora)) {
                equipos.guardar(con, idTorneo, e, orden, divisiones.get(e.getDivision()));
            }
            orden++;
        }
        Map<Integer, Integer> idsEquipos = equipos.ids(con, idTorneo);
        if (cambio("M", antes, ahora)) {
            movimientos.guardar(con, idTorneo, c.getMovimientos(), idsEquipos);
        }
        for (int i = 0; i < c.getFases().size(); i++) {
            if (cambio("F" + i, antes, ahora)) {
                fases.guardar(con, idTorneo, i, c.getFases().get(i), idsEquipos);
            }
        }
        Map<Integer, Equipo> plantillas = new HashMap<>();
        c.getEquipos().forEach(e -> plantillas.put(e.getId(), e));
        PartidoDAO.Claves claves = new PartidoDAO.Claves(idTorneo, fases.ids(con, idTorneo), idsEquipos, equipos.idsJugadores(con, idTorneo), plantillas);
        for (Partido p : c.getPartidos()) {
            if (cambio("P" + p.getId(), antes, ahora)) {
                partidos.guardar(con, p, claves);
            }
        }
        torneos.limpiarDivisiones(con, idTorneo);
        torneos.guardarCampeon(con, idTorneo, c.isTerminado() ? idsEquipos.get(c.getIdCampeon()) : null);
        return ahora;
    }

    /** Deletes rows that no longer exist, in dependency order: matches, then phases, then teams. */
    private void quitarSobrantes(Connection con, int idTorneo, Campeonato c) throws SQLException {
        for (Map.Entry<Integer, Integer> p : partidos.ids(con, idTorneo).entrySet()) {
            if (c.buscarPartido(p.getKey()) == null) {
                partidos.eliminar(con, p.getValue());
            }
        }
        fases.eliminarDesde(con, idTorneo, c.getFases().size());
        for (Map.Entry<Integer, Integer> e : equipos.ids(con, idTorneo).entrySet()) {
            if (c.buscarEquipo(e.getKey()) == null) {
                equipos.eliminar(con, e.getValue());
            }
        }
    }

    /**
     * Gives an id to players from very old files, which the database requires, and turns a repeated person
     * code into a new person, because one person cannot appear twice in the same tournament.
     */
    private static void numerarJugadores(Campeonato c) {
        Set<String> personas = new HashSet<>();
        for (Equipo e : c.getEquipos()) {
            for (Jugador j : new ArrayList<>(e.getJugadores())) {
                if (j.getId() <= 0) {
                    j.setId(c.nuevoIdJugador());
                }
                if (!personas.add(j.getCodigoPersona())) {
                    j.setCodigoPersona(null);
                    personas.add(j.getCodigoPersona());
                }
            }
        }
    }

    /**
     * Computes the fingerprint of every team, phase, match and of the division movements.
     *
     * @param c championship to fingerprint
     * @return the fingerprints by part
     * @throws PersistenciaException if a part cannot be serialized
     */
    Huellas huellas(Campeonato c) throws PersistenciaException {
        Huellas h = new Huellas();
        for (int i = 0; i < c.getEquipos().size(); i++) {
            Equipo e = c.getEquipos().get(i);
            h.porParte.put("E" + e.getId(), i + ":" + huella(e));
        }
        for (int i = 0; i < c.getFases().size(); i++) {
            h.porParte.put("F" + i, huella(c.getFases().get(i)));
        }
        for (Partido p : c.getPartidos()) {
            h.porParte.put("P" + p.getId(), huella(p));
        }
        h.porParte.put("M", huella(new ArrayList<>(c.getMovimientos())));
        return h;
    }

    private static boolean cambio(String parte, Huellas antes, Huellas ahora) {
        return !ahora.porParte.get(parte).equals(antes.porParte.get(parte));
    }

    /** Fingerprints a part as the SHA-256 of its Java serialization. */
    private static String huella(Serializable parte) throws PersistenciaException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream salida = new ObjectOutputStream(bytes)) {
            salida.writeObject(parte);
            salida.flush();
            return new BigInteger(1, MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray())).toString(36);
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new PersistenciaException("No se pudo revisar qué cambió", e);
        }
    }
}
