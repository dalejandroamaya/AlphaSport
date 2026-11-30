package alphasport.persistence.postgres;

import alphasport.model.Campeonato;
import alphasport.persistence.NotaJugador;
import alphasport.persistence.PersistenciaException;
import alphasport.persistence.RepositorioCampeonato;
import alphasport.persistence.RepositorioHistorial;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * PostgreSQL implementation of {@link RepositorioCampeonato} for one active championship, stored through
 * {@link CampeonatoDAO}. Every save is a transaction that increments the tournament version, so a concurrent
 * save from another program (desktop or web) is detected instead of overwritten.
 * <p>
 * Two modes exist:
 * <ul>
 * <li>{@link #de(ConexionDB, String)} and {@link #nuevo(ConexionDB)} bind the repository to one tournament
 * code, as {@link PostgresRepositorioCampeonatos} does; saving, archiving or deleting only touches that
 * tournament.</li>
 * <li>{@link #PostgresRepositorioCampeonato(ConexionDB)} uses the single active championship (tests and
 * {@link MigradorArchivos}) and fails if more than one is active.</li>
 * </ul>
 */
public class PostgresRepositorioCampeonato implements RepositorioCampeonato {

    private final ConexionDB conexion;
    private final CampeonatoDAO campeonatos = new CampeonatoDAO();
    private final CalificacionDAO calificaciones = new CalificacionDAO();
    private final boolean unico;
    // Bound tournament code; it changes when the championship is rebuilt with another code.
    private String codigo;
    // Tournament row as last read or saved by this program; null when there was none.
    private TorneoDAO.Cabecera conocido;
    private CampeonatoDAO.Huellas huellas = new CampeonatoDAO.Huellas();

    /**
     * Creates a repository for the single active championship.
     *
     * @param conexion database connection
     */
    public PostgresRepositorioCampeonato(ConexionDB conexion) {
        this(conexion, true, null);
    }

    private PostgresRepositorioCampeonato(ConexionDB conexion, boolean unico, String codigo) {
        this.conexion = conexion;
        this.unico = unico;
        this.codigo = codigo;
    }

    /**
     * Creates a repository bound to the active tournament with the given code.
     *
     * @param conexion database connection
     * @param codigo   championship code
     * @return the bound repository
     */
    public static PostgresRepositorioCampeonato de(ConexionDB conexion, String codigo) {
        return new PostgresRepositorioCampeonato(conexion, false, codigo);
    }

    /**
     * Creates a repository for a championship that does not exist yet; the first save creates it and binds
     * the repository to it.
     *
     * @param conexion database connection
     * @return the unbound repository
     */
    public static PostgresRepositorioCampeonato nuevo(ConexionDB conexion) {
        return new PostgresRepositorioCampeonato(conexion, false, null);
    }

    /** Reads the current row of this repository's tournament, or {@code null} if there is none. */
    private TorneoDAO.Cabecera enLaBase(Connection con) throws SQLException, PersistenciaException {
        if (!unico) {
            return codigo == null ? null : campeonatos.torneos().actual(con, codigo);
        }
        List<TorneoDAO.Cabecera> actuales = campeonatos.torneos().actuales(con);
        if (actuales.size() > 1) {
            throw new PersistenciaException("Hay " + actuales.size() + " campeonatos en curso: elija uno (cada uno se abre por su código).", null);
        }
        return actuales.isEmpty() ? null : actuales.get(0);
    }

    @Override
    public boolean existe() throws PersistenciaException {
        return conexion.ejecutar(con -> enLaBase(con) != null);
    }

    @Override
    public Optional<Campeonato> cargar() throws PersistenciaException {
        return conexion.ejecutar(con -> {
            conocido = enLaBase(con);
            if (conocido == null) {
                huellas = new CampeonatoDAO.Huellas();
                return Optional.empty();
            }
            codigo = conocido.codigo();
            Campeonato c = campeonatos.leer(con, conocido.id());
            huellas = campeonatos.huellas(c);
            return Optional.of(c);
        });
    }

    @Override
    public boolean desactualizado() throws PersistenciaException {
        return conexion.ejecutar(con -> !java.util.Objects.equals(conocido, enLaBase(con)));
    }

    @Override
    public void guardar(Campeonato c) throws PersistenciaException {
        boolean otroTorneo = conocido == null || !conocido.codigo().equals(c.getCodigo());
        CampeonatoDAO.Huellas[] nuevas = new CampeonatoDAO.Huellas[1];
        conocido = conexion.ejecutar(con -> {
            int id = otroTorneo ? reemplazarActual(con, c) : avanzar(con);
            nuevas[0] = campeonatos.escribir(con, id, c, otroTorneo ? new CampeonatoDAO.Huellas() : huellas);
            codigo = c.getCodigo();
            return enLaBase(con);
        });
        huellas = nuevas[0];
    }

    @Override
    public void reemplazar(Campeonato nuevo, boolean archivarAnterior) throws PersistenciaException {
        if (!archivarAnterior || conocido == null || conocido.codigo().equals(nuevo.getCodigo())) {
            guardar(nuevo);
            return;
        }
        CampeonatoDAO.Huellas[] nuevas = new CampeonatoDAO.Huellas[1];
        conocido = conexion.ejecutar(con -> {
            avanzar(con);
            // The active tournament moves to the history with its ids, replacing the copy made by the history.
            campeonatos.torneos().eliminarArchivado(con, conocido.codigo());
            campeonatos.torneos().archivar(con, conocido.id());
            int id = campeonatos.torneos().insertar(con, nuevo, TorneoDAO.ACTUAL);
            nuevas[0] = campeonatos.escribir(con, id, nuevo, new CampeonatoDAO.Huellas());
            codigo = nuevo.getCodigo();
            return enLaBase(con);
        });
        huellas = nuevas[0];
    }

    /**
     * {@inheritDoc}
     * The tournament row itself moves to the history, keeping its ids, ratings and votes and replacing any
     * existing copy; other championships are not touched.
     */
    @Override
    public void archivarEn(RepositorioHistorial historial, Campeonato c) throws PersistenciaException {
        guardar(c);
        conexion.ejecutar(con -> {
            avanzar(con);
            campeonatos.torneos().eliminarArchivado(con, conocido.codigo());
            campeonatos.torneos().archivar(con, conocido.id());
            return null;
        });
        conocido = null;
        codigo = null;
        huellas = new CampeonatoDAO.Huellas();
    }

    private int avanzar(Connection con) throws SQLException, PersistenciaException {
        if (!campeonatos.torneos().avanzarVersion(con, conocido.id(), conocido.version())) {
            throw conflicto();
        }
        return conocido.id();
    }

    /**
     * Replaces this repository's tournament with a championship that has another code (a new format or an
     * opened backup), moving its news to the new row.
     */
    private int reemplazarActual(Connection con, Campeonato c) throws SQLException, PersistenciaException {
        if (conocido == null) {
            if (enLaBase(con) != null) {
                // Another program created it in the meantime.
                throw conflicto();
            }
            return campeonatos.torneos().insertar(con, c, TorneoDAO.ACTUAL);
        }
        avanzar(con);
        int nuevo = campeonatos.torneos().insertar(con, c, TorneoDAO.ACTUAL);
        campeonatos.torneos().moverNoticias(con, conocido.id(), nuevo);
        campeonatos.torneos().eliminar(con, conocido.id());
        return nuevo;
    }

    private static PersistenciaException conflicto() {
        return new PersistenciaException("Otro programa cambió el campeonato al mismo tiempo. Se cargaron sus datos: revise e intente de nuevo.", null);
    }

    @Override
    public void eliminar() throws PersistenciaException {
        if (conocido == null) {
            return;
        }
        conexion.ejecutar(con -> {
            avanzar(con);
            return campeonatos.torneos().eliminar(con, conocido.id());
        });
        conocido = null;
        codigo = null;
        huellas = new CampeonatoDAO.Huellas();
    }

    @Override
    public void guardarNotas(int idPartido, List<NotaJugador> notas) throws PersistenciaException {
        if (conocido != null) {
            conexion.ejecutar(con -> {
                calificaciones.reemplazar(con, conocido.id(), idPartido, notas);
                return null;
            });
        }
    }
}
