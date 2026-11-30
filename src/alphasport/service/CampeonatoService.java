package alphasport.service;

import alphasport.model.Campeonato;
import alphasport.model.ConfiguracionTorneo;
import alphasport.model.Equipo;
import alphasport.model.MovimientoDivision;
import alphasport.model.Partido;
import alphasport.model.TipoFormato;
import alphasport.persistence.PersistenciaException;
import alphasport.persistence.RepositorioCampeonato;
import alphasport.persistence.RepositorioHistorial;
import alphasport.persistence.Serializacion;
import alphasport.persistence.UnidadDeTrabajo;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

/**
 * Life cycle of the active championship: creating it, its rules, advancing phases, the next season and the
 * divisions. It is also the entry point to the other services of the same championship, which share its
 * {@link ContextoCampeonato}: {@link #equipos()}, {@link #partidos()}, {@link #votacion()} and
 * {@link #historial()}. A new service of the same championship receives that context through {@link #contexto()}.
 */
public class CampeonatoService {

    private final ContextoCampeonato ctx;
    private final EquiposService equipos;
    private final VotacionService votacion;
    private final PartidosService partidos;
    private final HistorialService historial;

    /**
     * Creates the service with the system clock and no shared transaction.
     *
     * @param repositorio storage of the active championship
     * @param historial   storage of the archived championships
     */
    public CampeonatoService(RepositorioCampeonato repositorio, RepositorioHistorial historial) {
        this(repositorio, historial, Clock.systemDefaultZone());
    }

    /**
     * Creates the service with the given clock and no shared transaction.
     *
     * @param repositorio storage of the active championship
     * @param historial   storage of the archived championships
     * @param reloj       clock for match end times and the voting window
     */
    public CampeonatoService(RepositorioCampeonato repositorio, RepositorioHistorial historial, Clock reloj) {
        this(repositorio, historial, reloj, UnidadDeTrabajo.DIRECTA);
    }

    /**
     * Creates the service with the system clock and a unit of work; with PostgreSQL it is the same
     * {@code ConexionDB} used by the repositories.
     *
     * @param repositorio storage of the active championship
     * @param historial   storage of the archived championships
     * @param unidad      unit of work that groups the writes of one action
     */
    public CampeonatoService(RepositorioCampeonato repositorio, RepositorioHistorial historial, UnidadDeTrabajo unidad) {
        this(repositorio, historial, Clock.systemDefaultZone(), unidad);
    }

    /**
     * Creates the service and the services that share its context.
     *
     * @param repositorio storage of the active championship
     * @param historial   storage of the archived championships
     * @param reloj       clock for match end times and the voting window
     * @param unidad      unit of work that groups the writes of one action
     */
    public CampeonatoService(RepositorioCampeonato repositorio, RepositorioHistorial historial, Clock reloj, UnidadDeTrabajo unidad) {
        this.ctx = new ContextoCampeonato(repositorio, historial, reloj, unidad);
        this.equipos = new EquiposService(ctx);
        this.votacion = new VotacionService(ctx);
        this.partidos = new PartidosService(ctx, votacion);
        this.historial = new HistorialService(ctx);
    }

    /**
     * Returns the team service of this championship.
     *
     * @return the team service
     */
    public EquiposService equipos() {
        return equipos;
    }

    /**
     * Returns the match service of this championship.
     *
     * @return the match service
     */
    public PartidosService partidos() {
        return partidos;
    }

    /**
     * Returns the voting service of this championship.
     *
     * @return the voting service
     */
    public VotacionService votacion() {
        return votacion;
    }

    /**
     * Returns the history and backup service of this championship.
     *
     * @return the history service
     */
    public HistorialService historial() {
        return historial;
    }

    /**
     * Returns the shared state, for a new service of the same championship.
     *
     * @return the championship context
     */
    public ContextoCampeonato contexto() {
        return ctx;
    }

    /**
     * Sets the service that stores player photos and team crests.
     *
     * @param fotos photo service to use
     */
    public void usarFotos(FotosService fotos) {
        ctx.usarFotos(fotos);
    }

    /**
     * Returns the service that stores player photos and team crests.
     *
     * @return the photo service
     */
    public FotosService getFotos() {
        return ctx.fotos();
    }

    /**
     * Loads the stored championship; a read error is thrown so a new championship is never started on top of
     * one that could not be loaded.
     *
     * @throws PersistenciaException if the stored championship cannot be read
     */
    public void cargarGuardado() throws PersistenciaException {
        ctx.cargarGuardado();
    }

    /**
     * Reloads the championship if another program (desktop or web) changed it; called at the start of every
     * query and action.
     *
     * @throws ReglaNegocioException with code {@code CONEXION} if the database cannot be reached
     */
    public void sincronizar() {
        ctx.sincronizar();
    }

    /**
     * Tells whether there is an active championship.
     *
     * @return {@code true} if there is one
     */
    public boolean hayCampeonato() {
        return ctx.campeonato() != null;
    }

    /**
     * Returns the active championship.
     *
     * @return the championship, or {@code null} if there is none
     */
    public Campeonato getCampeonato() {
        return ctx.campeonato();
    }

    /**
     * Returns the engine that applies the rules to the active championship.
     *
     * @return the engine, or {@code null} without championship
     */
    public MotorCampeonato getMotor() {
        return ctx.motor();
    }

    /**
     * Finds a team of the active championship.
     *
     * @param id team identifier
     * @return the team
     * @throws ReglaNegocioException if the team does not exist
     */
    public Equipo buscarEquipo(int id) {
        return ctx.buscarEquipo(id);
    }

    /**
     * Finds a match of the active championship.
     *
     * @param id match identifier
     * @return the match
     * @throws ReglaNegocioException if the match does not exist
     */
    public Partido buscarPartido(int id) {
        return ctx.buscarPartido(id);
    }

    /**
     * Computes the cards and suspensions of the active championship.
     *
     * @return the sanctions
     */
    public Sanciones sanciones() {
        return new Sanciones(ctx.campeonato());
    }

    /**
     * Computes the championship-wide statistics: scorers, assists, best defence and fair play.
     *
     * @return the statistics
     */
    public EstadisticasCampeonato estadisticas() {
        return new EstadisticasCampeonato(ctx.campeonato());
    }

    /**
     * Creates a new championship. With {@code mismosEquipos} the current teams are copied and, if the current
     * championship is a finished league with the same divisions as the new one, promotions and relegations are
     * applied as in {@link #siguienteTemporada}.
     *
     * @param nombre        championship name
     * @param formato       competition format
     * @param configuracion tournament rules
     * @param mismosEquipos whether to copy the current teams
     * @return the summary of the movements applied, or {@code ""} if none
     * @throws ReglaNegocioException if the name is blank or no tie-breaker is chosen
     * @throws PersistenciaException if the new championship cannot be saved
     */
    public String crear(String nombre, TipoFormato formato, ConfiguracionTorneo configuracion, boolean mismosEquipos)
            throws PersistenciaException {
        return crear(nombre, formato, configuracion, mismosEquipos ? ctx.campeonato() : null);
    }

    /**
     * Creates the championship of this service. With {@code anterior}, which may belong to another service of
     * the same organizer, its teams are copied and, if it is a finished league with the same divisions,
     * promotions and relegations are applied.
     *
     * @param nombre        championship name
     * @param formato       competition format
     * @param configuracion tournament rules
     * @param anterior      championship to copy teams from, or {@code null}
     * @return the summary of the movements applied, or {@code ""} if none
     * @throws ReglaNegocioException if the name is blank or no tie-breaker is chosen
     * @throws PersistenciaException if the new championship cannot be saved
     */
    public String crear(String nombre, TipoFormato formato, ConfiguracionTorneo configuracion, Campeonato anterior)
            throws PersistenciaException {
        if (nombre == null || nombre.isBlank()) {
            throw new ReglaNegocioException("Escriba el nombre del campeonato.");
        }
        if (configuracion.getCriterios().isEmpty()) {
            throw new ReglaNegocioException("Escoja al menos un criterio de desempate.");
        }
        Campeonato nuevo = new Campeonato(nombre.trim(), formato, configuracion);
        // No match may be scheduled before this date.
        nuevo.setFechaCreacion(ctx.hoy().toString());
        List<MovimientoDivision> movimientos = new ArrayList<>();
        if (anterior != null) {
            boolean mismaLiga = formato == TipoFormato.LIGA && configuracion.getDivisiones() == anterior.getConfiguracion().getDivisiones();
            List<MovimientoDivision> calculados = mismaLiga && conAscensos(anterior) && anterior.isTerminado()
                    ? movimientos(anterior, new MotorCampeonato(anterior)) : List.of();
            nuevo.importarEquipos(anterior.getEquipos());
            // importarEquipos assigns new ids, so each movement is matched to the team with the same name.
            for (MovimientoDivision m : calculados) {
                Equipo e = nuevo.buscarEquipoPorNombre(m.nombreEquipo());
                if (e != null) {
                    e.setDivision(m.divisionNueva());
                    movimientos.add(m.conEquipo(e.getId()));
                }
            }
        }
        nuevo.setMovimientos(movimientos);
        ctx.reemplazarPor(nuevo);
        return MovimientoDivision.resumen(movimientos);
    }

    private static boolean conAscensos(Campeonato c) {
        return c.getFormato() == TipoFormato.LIGA && c.tieneDivisiones() && c.getConfiguracion().getAscensos() > 0;
    }

    /**
     * Discards the active championship without saving it in the history, for example when it was created by
     * mistake.
     *
     * @throws ReglaNegocioException if there is no championship
     * @throws PersistenciaException if the storage rejects the deletion
     */
    public void cancelar() throws PersistenciaException {
        ctx.exigirCampeonato();
        ctx.repositorio().eliminar();
        ctx.usar(null);
    }

    /**
     * Finishes the championship: it moves to the history as it is and stops being active; other championships
     * are not touched.
     *
     * @throws ReglaNegocioException if there is no championship or it has no played matches
     * @throws PersistenciaException if the storage rejects the change
     */
    public void terminar() throws PersistenciaException {
        ctx.terminar();
    }

    /**
     * Returns the user id of the organizer who owns this championship.
     *
     * @return the owner id, or {@code 0} without owner
     */
    public int propietario() {
        return ctx.propietario();
    }

    /**
     * Rebuilds the championship with another format and rules, keeping the teams and their squads; the fixture
     * and the previous results are discarded.
     *
     * @param nombre        new name, or blank to keep the current one
     * @param formato       new competition format
     * @param configuracion new tournament rules
     * @throws ReglaNegocioException if there is no championship or no tie-breaker is chosen
     * @throws PersistenciaException if the storage rejects the change
     */
    public void cambiarFormato(String nombre, TipoFormato formato, ConfiguracionTorneo configuracion)
            throws PersistenciaException {
        ctx.exigirCampeonato();
        if (configuracion.getCriterios().isEmpty()) {
            throw new ReglaNegocioException("Escoja al menos un criterio de desempate.");
        }
        String limpio = nombre == null || nombre.isBlank() ? ctx.campeonato().getNombreCampeonato() : nombre.trim();
        Campeonato nuevo = new Campeonato(limpio, formato, configuracion);
        nuevo.importarEquipos(ctx.campeonato().getEquipos());
        ctx.usar(nuevo);
        ctx.guardar();
    }

    /**
     * Starts the next tournament with the same teams, squads and rules: the Clausura of a short tournament or
     * the next season of a league. In a league with divisions, the top teams of each division are promoted and
     * the bottom ones relegated.
     *
     * @param nombre name of the new tournament
     * @return the summary of the movements applied, or {@code ""} if none
     * @throws ReglaNegocioException if there is no championship, the name is blank, the format has no next
     *                               season, or a league with divisions has not finished
     * @throws PersistenciaException if the storage rejects the change
     */
    public String siguienteTemporada(String nombre) throws PersistenciaException {
        ctx.exigirCampeonato();
        if (nombre == null || nombre.isBlank()) {
            throw new ReglaNegocioException("Escriba el nombre del nuevo torneo.");
        }
        if (ctx.campeonato().getFormato() != TipoFormato.TORNEO_CORTO && ctx.campeonato().getFormato() != TipoFormato.LIGA) {
            throw new ReglaNegocioException("La siguiente temporada solo existe en los formatos Liga y Apertura/Clausura.");
        }
        List<MovimientoDivision> movimientos = List.of();
        if (conAscensos(ctx.campeonato())) {
            if (!ctx.campeonato().isTerminado()) {
                throw new ReglaNegocioException("Termine la temporada (hasta tener campeón) para saber quién asciende y quién desciende.");
            }
            movimientos = movimientos(ctx.campeonato(), ctx.motor());
        }
        List<MovimientoDivision> aplicar = movimientos;
        return ctx.enUnaTransaccion(() -> {
            siguienteTorneoCorto(nombre);
            // The copy keeps the team ids.
            for (MovimientoDivision m : aplicar) {
                Equipo e = ctx.campeonato().buscarEquipo(m.idEquipo());
                if (e != null) {
                    e.setDivision(m.divisionNueva());
                }
            }
            // Records why each team is in its division.
            ctx.campeonato().setMovimientos(aplicar);
            ctx.guardar();
            return MovimientoDivision.resumen(aplicar);
        });
    }

    /**
     * Computes the promotions and relegations of a finished league: the last {@code ascensos} teams of each
     * division go down and the first ones of the division below go up, always leaving at least one team in each.
     */
    private static List<MovimientoDivision> movimientos(Campeonato c, MotorCampeonato motor) {
        int indiceFase = 0;
        int divisiones = c.getFases().get(indiceFase).getGrupos().size();
        String temporada = c.getNombreCampeonato();
        List<MovimientoDivision> lista = new ArrayList<>();
        for (int d = 0; d + 1 < divisiones; d++) {
            List<Integer> arriba = MotorCampeonato.ids(motor.tablaDeGrupo(indiceFase, d));
            List<Integer> abajo = MotorCampeonato.ids(motor.tablaDeGrupo(indiceFase, d + 1));
            int k = Math.min(c.getConfiguracion().getAscensos(), Math.min(arriba.size(), abajo.size()) - 1);
            for (int i = 0; i < Math.max(0, k); i++) {
                int sube = abajo.get(i);
                lista.add(new MovimientoDivision(sube, c.nombreDe(sube), d + 1, d, i + 1, temporada));
            }
            for (int i = arriba.size() - Math.max(0, k); i < arriba.size(); i++) {
                int baja = arriba.get(i);
                lista.add(new MovimientoDivision(baja, c.nombreDe(baja), d, d + 1, i + 1, temporada));
            }
        }
        return lista;
    }

    private void siguienteTorneoCorto(String nombre) throws PersistenciaException {
        ctx.exigirCampeonato();
        if (nombre == null || nombre.isBlank()) {
            throw new ReglaNegocioException("Escriba el nombre del nuevo torneo.");
        }
        Campeonato copia = Serializacion.copiaProfunda(ctx.campeonato());
        copia.setNombreCampeonato(nombre.trim());
        copia.setFechaCreacion(ctx.hoy().toString());
        copia.getPartidos().clear();
        copia.getFases().clear();
        copia.setPasoActual(0);
        copia.setIdCampeon(Campeonato.SIN_CAMPEON);
        copia.setSemilla(System.currentTimeMillis());
        copia.setCodigo(null);
        copia.setFechaArchivo(null);
        copia.getEquipos().removeIf(Equipo::isRetirado);
        // The previous season's movements do not belong to this one.
        copia.setMovimientos(List.of());
        ctx.reemplazarPor(copia);
    }

    /**
     * Starts the championship or advances it to its next phase; a finished championship is archived.
     *
     * @return the message describing what happened
     * @throws ReglaNegocioException if there is no championship, a team lacks a complete squad to start, or the
     *                               engine cannot advance
     * @throws PersistenciaException if the storage rejects the change
     */
    public String avanzar() throws PersistenciaException {
        ctx.exigirCampeonato();
        String mensaje;
        if (!ctx.campeonato().isIniciado()) {
            ReglasPlantilla.validarParaIniciar(ctx.campeonato());
        }
        try {
            mensaje = ctx.campeonato().isIniciado() ? ctx.motor().avanzar() : ctx.motor().iniciar();
        } catch (IllegalStateException e) {
            throw new ReglaNegocioException(e.getMessage());
        }
        return ctx.enUnaTransaccion(() -> {
            ctx.guardar();
            if (ctx.campeonato().isTerminado()) {
                ctx.archivar();
            }
            return mensaje;
        });
    }

    /**
     * Adds a division at the end (Liga B, Liga C...).
     *
     * @return the message for the user
     * @throws ReglaNegocioException if it is not a league that has not started, or the maximum is reached
     * @throws PersistenciaException if the storage rejects the change
     */
    public String agregarDivision() throws PersistenciaException {
        ctx.exigirLigaSinIniciar();
        ConfiguracionTorneo cfg = ctx.campeonato().getConfiguracion();
        if (cfg.getDivisiones() >= ConfiguracionTorneo.MAXIMO_DIVISIONES) {
            throw new ReglaNegocioException("Se permiten como máximo " + ConfiguracionTorneo.MAXIMO_DIVISIONES + " divisiones.");
        }
        cfg.setDivisiones(cfg.getDivisiones() + 1);
        ctx.guardar();
        return "Se creó la " + ConfiguracionTorneo.nombreDivision(cfg.getDivisiones() - 1) + ". Asígnele equipos.";
    }

    /**
     * Removes the last division; its teams move to the division above.
     *
     * @return the message for the user
     * @throws ReglaNegocioException if it is not a league that has not started, or it has a single division
     * @throws PersistenciaException if the storage rejects the change
     */
    public String quitarDivision() throws PersistenciaException {
        ctx.exigirLigaSinIniciar();
        ConfiguracionTorneo cfg = ctx.campeonato().getConfiguracion();
        if (cfg.getDivisiones() <= 1) {
            throw new ReglaNegocioException("La liga ya tiene una sola división.");
        }
        int ultima = cfg.getDivisiones() - 1;
        List<Equipo> movidos = ctx.campeonato().equiposDeDivision(ultima);
        for (Equipo e : movidos) {
            e.setDivision(ultima - 1);
        }
        cfg.setDivisiones(ultima);
        ctx.guardar();
        return "Se quitó la " + ConfiguracionTorneo.nombreDivision(ultima) + "."
                + (movidos.isEmpty() ? "" : " Sus " + movidos.size() + " equipos pasaron a la " + ConfiguracionTorneo.nombreDivision(ultima - 1) + ".");
    }

    /**
     * Replaces the tie-breaker criteria, in order of application.
     *
     * @param criterios new criteria
     * @throws ReglaNegocioException if there is no championship or the list is empty
     * @throws PersistenciaException if the storage rejects the change
     */
    public void cambiarCriterios(List<alphasport.model.CriterioDesempate> criterios) throws PersistenciaException {
        ctx.exigirCampeonato();
        if (criterios.isEmpty()) {
            throw new ReglaNegocioException("Debe haber al menos un criterio de desempate.");
        }
        ctx.campeonato().getConfiguracion().setCriterios(new ArrayList<>(criterios));
        ctx.guardar();
    }
}
