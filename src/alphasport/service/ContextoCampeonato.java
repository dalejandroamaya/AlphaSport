package alphasport.service;

import alphasport.model.Campeonato;
import alphasport.model.Equipo;
import alphasport.model.Partido;
import alphasport.model.TipoFormato;
import alphasport.persistence.PersistenciaException;
import alphasport.persistence.RepositorioCampeonato;
import alphasport.persistence.RepositorioFotosEnMemoria;
import alphasport.persistence.RepositorioHistorial;
import alphasport.persistence.UnidadDeTrabajo;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Active championship shared by {@link CampeonatoService}, {@link EquiposService}, {@link PartidosService},
 * {@link VotacionService} and {@link HistorialService}. It keeps the championship in memory with its
 * {@link MotorCampeonato}, saves it through the {@link RepositorioCampeonato}, groups the writes of one action
 * in a transaction and reloads the stored state when a write fails, so each service only deals with its rules.
 */
public final class ContextoCampeonato {

    private final RepositorioCampeonato repositorio;
    private final RepositorioHistorial historial;
    private final UnidadDeTrabajo unidad;
    // [REQ-07] Clock for match end times and the voting window; tests move it forward.
    private final Clock reloj;
    // Greater than zero while an action runs inside the unit of work.
    private int enCurso;
    // Whether the running action already wrote something, so a failure must reload the stored state.
    private boolean escribio;
    private FotosService fotos = new FotosService(new RepositorioFotosEnMemoria());
    private Campeonato campeonato;
    private MotorCampeonato motor;
    private int propietario;

    /**
     * Creates the context.
     *
     * @param repositorio storage of the active championship
     * @param historial   storage of the archived championships
     * @param reloj       clock used for times and the voting window
     * @param unidad      unit of work that groups the writes of one action
     */
    public ContextoCampeonato(RepositorioCampeonato repositorio, RepositorioHistorial historial, Clock reloj, UnidadDeTrabajo unidad) {
        this.repositorio = repositorio;
        this.historial = historial;
        this.reloj = reloj;
        this.unidad = unidad;
    }

    /**
     * Returns the active championship.
     *
     * @return the championship, or {@code null} if there is none
     */
    public Campeonato campeonato() {
        return campeonato;
    }

    /**
     * Returns the engine that applies the rules to the active championship.
     *
     * @return the engine, or {@code null} without championship
     */
    public MotorCampeonato motor() {
        return motor;
    }

    /**
     * Returns the service that stores player photos and team crests.
     *
     * @return the photo service
     */
    public FotosService fotos() {
        return fotos;
    }

    /**
     * Replaces the photo service; the application factory sets the real storage.
     *
     * @param fotos photo service to use
     */
    void usarFotos(FotosService fotos) {
        this.fotos = fotos;
    }

    /**
     * Returns the current time of the service clock.
     *
     * @return milliseconds since 1970
     */
    public long ahora() {
        return reloj.millis();
    }

    /**
     * Returns today's date according to the service clock.
     *
     * @return the current date
     */
    public java.time.LocalDate hoy() {
        return java.time.LocalDate.now(reloj);
    }

    /**
     * Returns the storage of the active championship.
     *
     * @return the championship repository
     */
    RepositorioCampeonato repositorio() {
        return repositorio;
    }

    /**
     * Returns the storage of the archived championships.
     *
     * @return the history repository
     */
    RepositorioHistorial repositorioHistorial() {
        return historial;
    }

    /**
     * Returns the user id of the organizer who owns this championship.
     *
     * @return the owner id, or {@code 0} without owner or in single-championship mode
     */
    public int propietario() {
        return propietario;
    }

    /**
     * Sets the owner when {@link GestorCampeonatos} creates a championship or an organizer takes one without
     * owner. Every championship that later passes through this context (another format, a backup, the next
     * season) keeps that owner, so a backup from another organizer does not change it.
     *
     * @param id user id of the owner
     */
    void asignarPropietario(int id) {
        propietario = id;
        if (campeonato != null) {
            campeonato.setPropietario(id);
        }
    }

    /**
     * Makes the given championship the active one, applying the known owner and rebuilding the engine.
     *
     * @param c championship to use, or {@code null} to leave none
     */
    void usar(Campeonato c) {
        if (c != null) {
            if (propietario > 0) {
                c.setPropietario(propietario);
            } else {
                propietario = c.getPropietario();
            }
        }
        campeonato = c;
        motor = c == null ? null : new MotorCampeonato(c);
    }

    /**
     * Loads the stored championship. A read error is thrown so a new championship is never started on top of
     * one that could not be loaded.
     *
     * @throws PersistenciaException if the stored championship cannot be read
     */
    void cargarGuardado() throws PersistenciaException {
        repositorio.cargar().ifPresent(this::usar);
    }

    /**
     * Reloads the championship if another program (desktop or web) changed it in the database.
     *
     * @throws ReglaNegocioException with code {@code CONEXION} if the database cannot be reached
     */
    void sincronizar() {
        try {
            if (repositorio.desactualizado()) {
                usar(repositorio.cargar().orElse(null));
            }
        } catch (PersistenciaException e) {
            throw new ReglaNegocioException("CONEXION", e.getMessage());
        }
    }

    /**
     * Reads the archived championships.
     *
     * @return the championships of the history
     * @throws ReglaNegocioException with code {@code CONEXION} if the database cannot be reached
     */
    List<Campeonato> historialGuardado() {
        try {
            return historial.listar();
        } catch (PersistenciaException e) {
            throw new ReglaNegocioException("CONEXION", e.getMessage());
        }
    }

    /**
     * Checks that there is an active championship.
     *
     * @throws ReglaNegocioException if there is none
     */
    public void exigirCampeonato() {
        if (campeonato == null) {
            throw new ReglaNegocioException("Primero cree un campeonato.");
        }
    }

    /**
     * Checks that the championship has not started, so new teams can still join.
     *
     * @throws ReglaNegocioException if it already started
     */
    void exigirNoIniciado() {
        if (campeonato.isIniciado()) {
            throw new ReglaNegocioException("El campeonato ya inició: no se pueden agregar equipos nuevos.");
        }
    }

    /**
     * Checks that the championship is a league that has not started, the only case where divisions change.
     *
     * @throws ReglaNegocioException if there is no championship, it is not a league or it already started
     */
    void exigirLigaSinIniciar() {
        exigirCampeonato();
        if (campeonato.getFormato() != TipoFormato.LIGA) {
            throw new ReglaNegocioException("Las divisiones solo existen en el formato Liga.");
        }
        if (campeonato.isIniciado()) {
            throw new ReglaNegocioException("El campeonato ya inició: las divisiones se cambian antes de iniciar o en la siguiente temporada.");
        }
    }

    /**
     * Finds a team of the active championship.
     *
     * @param id team identifier
     * @return the team
     * @throws ReglaNegocioException if the team does not exist
     */
    public Equipo buscarEquipo(int id) {
        Equipo equipo = campeonato.buscarEquipo(id);
        if (equipo == null) {
            throw new ReglaNegocioException("El equipo no existe.");
        }
        return equipo;
    }

    /**
     * Finds a match of the active championship.
     *
     * @param id match identifier
     * @return the match
     * @throws ReglaNegocioException if the match does not exist
     */
    public Partido buscarPartido(int id) {
        Partido partido = campeonato.buscarPartido(id);
        if (partido == null) {
            throw new ReglaNegocioException("El partido no existe.");
        }
        return partido;
    }

    /**
     * Saves the active championship.
     *
     * @throws PersistenciaException if the database rejects the save
     */
    void guardar() throws PersistenciaException {
        persistir(() -> repositorio.guardar(campeonato));
    }

    /** Write operation against the storage. */
    @FunctionalInterface
    interface Escritura {

        /**
         * Runs the write.
         *
         * @throws PersistenciaException if the storage rejects it
         */
        void ejecutar() throws PersistenciaException;
    }

    /**
     * Runs a write; if it fails outside a transaction, the change is discarded by reloading the stored state.
     *
     * @param escritura write to run
     * @throws PersistenciaException if the storage rejects the write
     */
    void persistir(Escritura escritura) throws PersistenciaException {
        if (enCurso > 0) {
            // On failure, enUnaTransaccion rolls back and reloads the stored state.
            escribio = true;
            escritura.ejecutar();
            return;
        }
        try {
            escritura.ejecutar();
        } catch (PersistenciaException e) {
            volverALoGuardado(e);
            throw e;
        }
    }

    /**
     * Runs the writes of one action in a single transaction: all of them are saved or none. If something fails
     * after writing, the database stays as it was and the championship is reloaded, because the in-memory copy
     * already had the change.
     *
     * @param <T>  type of the result
     * @param paso action to run
     * @return the result of the action
     * @throws PersistenciaException if the storage rejects a write
     */
    <T> T enUnaTransaccion(UnidadDeTrabajo.Paso<T> paso) throws PersistenciaException {
        if (enCurso > 0) {
            // Already inside a transaction: join it.
            return paso.hacer();
        }
        enCurso++;
        escribio = false;
        try {
            return unidad.enTransaccion(paso);
        } catch (PersistenciaException | RuntimeException e) {
            if (escribio) {
                volverALoGuardado(e);
            }
            throw e;
        } finally {
            enCurso--;
        }
    }

    private void volverALoGuardado(Exception error) {
        try {
            usar(repositorio.cargar().orElse(null));
        } catch (PersistenciaException sinConexion) {
            // Without a connection, the next action synchronizes again.
            error.addSuppressed(sinConexion);
        }
    }

    /**
     * Saves a copy of the active championship in the history if it already has played matches.
     *
     * @return {@code true} if it was archived
     * @throws PersistenciaException if the storage rejects a write
     */
    boolean archivar() throws PersistenciaException {
        if (campeonato == null || campeonato.getPartidos().stream().noneMatch(Partido::isJugado)) {
            return false;
        }
        if (campeonato.getFechaArchivo() == null || campeonato.isTerminado()) {
            campeonato.setFechaArchivo(LocalDate.now().toString());
        }
        return enUnaTransaccion(() -> {
            persistir(() -> historial.archivar(campeonato));
            guardar();
            return true;
        });
    }

    /**
     * Finishes the championship: it moves to the history with its ids, ratings and votes and stops being active.
     *
     * @throws ReglaNegocioException if there is no championship or it has no played matches (it must be deleted instead)
     * @throws PersistenciaException if the storage rejects a write
     */
    void terminar() throws PersistenciaException {
        exigirCampeonato();
        if (campeonato.getPartidos().stream().noneMatch(Partido::isJugado)) {
            throw new ReglaNegocioException("Este campeonato todavía no tiene partidos jugados: no hay nada que guardar en el historial. "
                    + "Si ya no lo necesita, elimínelo.");
        }
        if (campeonato.getFechaArchivo() == null) {
            campeonato.setFechaArchivo(LocalDate.now().toString());
        }
        enUnaTransaccion(() -> {
            persistir(() -> repositorio.archivarEn(historial, campeonato));
            return null;
        });
        usar(null);
    }

    /**
     * Makes {@code nuevo} the active championship. If the current one has played matches, it stays in the
     * history with its ids, so ratings and votes that reference its players and matches remain valid.
     *
     * @param nuevo championship that replaces the current one
     * @throws PersistenciaException if the storage rejects a write
     */
    void reemplazarPor(Campeonato nuevo) throws PersistenciaException {
        enUnaTransaccion(() -> {
            boolean archivado = archivar();
            usar(nuevo);
            persistir(() -> repositorio.reemplazar(nuevo, archivado));
            return null;
        });
    }
}
