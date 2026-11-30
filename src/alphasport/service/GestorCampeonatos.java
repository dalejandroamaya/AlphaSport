package alphasport.service;

import alphasport.model.Campeonato;
import alphasport.model.ConfiguracionTorneo;
import alphasport.model.Permiso;
import alphasport.model.Rol;
import alphasport.model.TipoFormato;
import alphasport.model.Usuario;
import alphasport.persistence.PersistenciaException;
import alphasport.persistence.RepositorioCampeonato;
import alphasport.persistence.RepositorioCampeonatos;
import alphasport.persistence.RepositorioHistorial;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Manages the active championships. Each one has its own {@link CampeonatoService} with its
 * {@link ContextoCampeonato}, version and change control, so teams, matches, votes and news never mix. It also
 * holds the access rules:
 * <ul>
 * <li>Organizer: sees and manages only the championships it created or took without owner.</li>
 * <li>Fan: sees every active championship and changes none.</li>
 * </ul>
 * {@link #unico(CampeonatoService)} creates a single-championship manager without owners (tests and the file
 * storage).
 */
public class GestorCampeonatos {

    /** Creates the service of a championship on its repository, with the application's history, clock and photos. */
    @FunctionalInterface
    public interface FabricaServicio {

        /**
         * Creates the service.
         *
         * @param repositorio storage of the championship
         * @return the championship service
         */
        CampeonatoService crear(RepositorioCampeonato repositorio);
    }

    /**
     * Row shown in the championship lists.
     *
     * @param codigo          championship code
     * @param nombre          championship name
     * @param formato         competition format
     * @param estado          {@code Por iniciar}, {@code En curso} or {@code Terminado}
     * @param fase            current matchday, phase or round, in words
     * @param propietario     user id of the owning organizer, or {@code 0} without owner
     * @param organizador     name of the owner, or {@code null}
     * @param equipos         number of active teams
     * @param partidosJugados number of played matches
     * @param partidos        total number of matches
     */
    public record Resumen(String codigo, String nombre, TipoFormato formato, String estado, String fase, int propietario,
            String organizador, int equipos, int partidosJugados, int partidos) {
    }

    /**
     * Newly created championship.
     *
     * @param servicio    service of the new championship
     * @param movimientos summary of the promotions and relegations applied, or {@code ""} if none
     */
    public record Creado(CampeonatoService servicio, String movimientos) {
    }

    private final RepositorioCampeonatos repositorios;
    private final RepositorioHistorial historial;
    private final FabricaServicio fabrica;
    // Single-championship mode; null when several are allowed.
    private final CampeonatoService unico;
    private final List<CampeonatoService> abiertos = new ArrayList<>();

    /**
     * Creates a manager for several active championships.
     *
     * @param repositorios storage of the active championships
     * @param historial    storage of the archived championships
     * @param fabrica      creates the service of each championship
     */
    public GestorCampeonatos(RepositorioCampeonatos repositorios, RepositorioHistorial historial, FabricaServicio fabrica) {
        this.repositorios = repositorios;
        this.historial = historial;
        this.fabrica = fabrica;
        this.unico = null;
    }

    private GestorCampeonatos(CampeonatoService unico) {
        this.repositorios = null;
        this.historial = null;
        this.fabrica = null;
        this.unico = unico;
    }

    /**
     * Creates a manager with a single championship and no owners, used by the tests and the file storage.
     *
     * @param servicio service of the only championship
     * @return the manager
     */
    public static GestorCampeonatos unico(CampeonatoService servicio) {
        return new GestorCampeonatos(servicio);
    }

    /**
     * Tells whether this manager works with a single championship.
     *
     * @return {@code true} in single-championship mode
     */
    public boolean esUnico() {
        return unico != null;
    }

    /**
     * Lists the active championships the user can see: all of them for a fan, only its own for an organizer.
     * They are read again every time because another program may have created or finished one.
     *
     * @param u signed-in user
     * @return the visible championships
     * @throws ReglaNegocioException with code {@code LOGIN} without user, or {@code CONEXION} if the storage fails
     */
    public synchronized List<Resumen> activos(Usuario u) {
        exigirUsuario(u);
        if (unico != null) {
            unico.sincronizar();
            return unico.hayCampeonato() ? List.of(resumen(unico, null)) : List.of();
        }
        List<Resumen> lista = new ArrayList<>();
        for (RepositorioCampeonatos.Activo a : leerActivos()) {
            if (puedeVer(u, a.propietario())) {
                abierto(a.codigo()).ifPresent(s -> lista.add(resumen(s, a.organizador())));
            }
        }
        return lista;
    }

    /**
     * Lists the active championships without owner that an organizer can take; empty for other roles.
     *
     * @param u signed-in user
     * @return the championships without owner
     * @throws ReglaNegocioException with code {@code LOGIN} without user, or {@code CONEXION} if the storage fails
     */
    public synchronized List<Resumen> sinOrganizador(Usuario u) {
        exigirUsuario(u);
        if (unico != null || !u.puede(Permiso.GESTIONAR_CAMPEONATO)) {
            return List.of();
        }
        List<Resumen> lista = new ArrayList<>();
        for (RepositorioCampeonatos.Activo a : leerActivos()) {
            if (a.propietario() == 0) {
                abierto(a.codigo()).ifPresent(s -> lista.add(resumen(s, null)));
            }
        }
        return lista;
    }

    /**
     * Returns a championship the user can see.
     *
     * @param codigo championship code
     * @param u      signed-in user
     * @return the championship service
     * @throws ReglaNegocioException with code {@code LOGIN} without user, {@code CAMPEONATO} if it is not active,
     *                               or {@code PERMISO} if it belongs to another organizer
     */
    public synchronized CampeonatoService paraLeer(String codigo, Usuario u) {
        exigirUsuario(u);
        CampeonatoService s = buscar(codigo);
        if (!puedeVer(u, s.propietario())) {
            throw new ReglaNegocioException("PERMISO", "Este campeonato es de otro organizador: solo puede ver y gestionar los suyos.");
        }
        return s;
    }

    /**
     * Returns a championship the user can change: only its owner, and only with a role that manages championships.
     *
     * @param codigo championship code
     * @param u      signed-in user
     * @return the championship service
     * @throws ReglaNegocioException with code {@code LOGIN} without user, {@code CAMPEONATO} if it is not active,
     *                               or {@code PERMISO} if the role cannot manage or the user is not the owner
     */
    public synchronized CampeonatoService paraGestionar(String codigo, Usuario u) {
        exigirUsuario(u);
        if (!u.puede(Permiso.GESTIONAR_CAMPEONATO)) {
            throw new ReglaNegocioException("PERMISO", "Su rol (" + u.getRol().getNombre() + ") no puede crear, editar ni eliminar.");
        }
        CampeonatoService s = buscar(codigo);
        if (!esDueno(u, s.propietario())) {
            throw new ReglaNegocioException("PERMISO", s.propietario() == 0
                    ? "Este campeonato no tiene organizador: tómelo antes de gestionarlo."
                    : "Este campeonato es de otro organizador: solo puede gestionar los suyos.");
        }
        return s;
    }

    /**
     * Returns the championship to use when a request does not name one: the only one the user can see, if
     * exactly one exists. It never picks the first of several.
     *
     * @param u signed-in user, or {@code null}
     * @return the championship, or empty if the user must choose
     * @throws ReglaNegocioException with code {@code CONEXION} if the storage fails
     */
    public synchronized Optional<CampeonatoService> porDefecto(Usuario u) {
        if (u == null) {
            return Optional.empty();
        }
        if (unico != null) {
            return Optional.of(unico);
        }
        List<RepositorioCampeonatos.Activo> visibles = leerActivos().stream().filter(a -> puedeVer(u, a.propietario())).toList();
        return visibles.size() == 1 ? abierto(visibles.get(0).codigo()) : Optional.empty();
    }

    /**
     * Creates a championship owned by the organizer. With {@code origen}, the teams of that championship are
     * copied and promotions and relegations applied when they apply. In single-championship mode it replaces
     * the current one.
     *
     * @param u             signed-in organizer
     * @param nombre        championship name
     * @param formato       competition format
     * @param configuracion tournament rules
     * @param origen        code of another championship of the organizer to copy teams from, or {@code null}
     * @return the new championship and the movements applied
     * @throws ReglaNegocioException with code {@code LOGIN} without user, {@code PERMISO} if the role cannot create
     *                               or does not own {@code origen}, or with the first invalid rule
     * @throws PersistenciaException if the new championship cannot be saved
     */
    public synchronized Creado crear(Usuario u, String nombre, TipoFormato formato, ConfiguracionTorneo configuracion, String origen)
            throws PersistenciaException {
        exigirUsuario(u);
        if (!u.puede(Permiso.GESTIONAR_CAMPEONATO)) {
            throw new ReglaNegocioException("PERMISO", "Su rol (" + u.getRol().getNombre() + ") no puede crear campeonatos.");
        }
        if (unico != null) {
            return new Creado(unico, unico.crear(nombre, formato, configuracion, origen != null));
        }
        Campeonato anterior = origen == null || origen.isBlank() ? null : paraGestionar(origen, u).getCampeonato();
        CampeonatoService nuevo = fabrica.crear(repositorios.nuevo());
        nuevo.contexto().asignarPropietario(u.getId());
        String movimientos = nuevo.crear(nombre, formato, configuracion, anterior);
        abiertos.add(nuevo);
        return new Creado(nuevo, movimientos);
    }

    /**
     * Opens a {@code .dat} backup as one more championship of the organizer, who becomes its owner. If that
     * championship is already active, the backup enters with a new code and never replaces it. In
     * single-championship mode it replaces the current one.
     *
     * @param u     signed-in organizer
     * @param datos backup bytes
     * @return the service of the opened championship
     * @throws ReglaNegocioException with code {@code LOGIN} without user or {@code PERMISO} if the role cannot manage
     * @throws PersistenciaException if the backup is invalid or cannot be saved
     */
    public synchronized CampeonatoService abrirRespaldo(Usuario u, byte[] datos) throws PersistenciaException {
        exigirUsuario(u);
        if (!u.puede(Permiso.GESTIONAR_CAMPEONATO)) {
            throw new ReglaNegocioException("PERMISO", "Su rol (" + u.getRol().getNombre() + ") no puede abrir respaldos.");
        }
        if (unico != null) {
            unico.historial().abrirRespaldo(datos);
            return unico;
        }
        Campeonato abierto = alphasport.persistence.Serializacion.desdeBytes(datos);
        if (leerActivos().stream().anyMatch(a -> a.codigo().equals(abierto.getCodigo()))) {
            // Already active: the backup enters as another championship.
            abierto.setCodigo(null);
        }
        CampeonatoService nuevo = fabrica.crear(repositorios.nuevo());
        // A backup from another organizer belongs to whoever opens it.
        nuevo.contexto().asignarPropietario(u.getId());
        nuevo.contexto().reemplazarPor(abierto);
        abiertos.add(nuevo);
        return nuevo;
    }

    /**
     * Finishes a championship of the organizer: it moves to the history and stops being active; the others are
     * not touched.
     *
     * @param codigo championship code
     * @param u      signed-in organizer
     * @throws ReglaNegocioException if the user may not manage it, it is not active or it has no played matches
     * @throws PersistenciaException if the storage rejects the change
     */
    public synchronized void terminar(String codigo, Usuario u) throws PersistenciaException {
        CampeonatoService s = paraGestionar(codigo, u);
        s.terminar();
        olvidarVacios();
    }

    /**
     * Assigns an active championship without owner to the organizer.
     *
     * @param codigo championship code
     * @param u      signed-in organizer with an account
     * @return the service of the taken championship
     * @throws ReglaNegocioException with code {@code PERMISO} if the user is not an organizer with an account or the
     *                               championship already has an owner, or {@code CAMPEONATO} if it is not active
     * @throws PersistenciaException if the storage rejects the change
     */
    public synchronized CampeonatoService tomar(String codigo, Usuario u) throws PersistenciaException {
        exigirUsuario(u);
        if (unico != null || !u.puede(Permiso.GESTIONAR_CAMPEONATO) || u.getId() <= 0) {
            throw new ReglaNegocioException("PERMISO", "Solo un Organizador con cuenta puede tomar un campeonato.");
        }
        CampeonatoService s = buscar(codigo);
        if (!repositorios.tomar(codigo, u.getId())) {
            throw new ReglaNegocioException("PERMISO", "Ese campeonato ya tiene organizador.");
        }
        s.contexto().asignarPropietario(u.getId());
        // Taking it changed the row version.
        s.sincronizar();
        return s;
    }

    /** Releases the services whose championship is no longer active (deleted or finished). */
    public synchronized void olvidarVacios() {
        if (unico == null) {
            abiertos.removeIf(s -> !s.hayCampeonato());
        }
    }

    /**
     * Lists the archived championships the user can see: only its own for an organizer, all of them for a fan.
     *
     * @param u signed-in user
     * @return the visible archived championships
     * @throws ReglaNegocioException with code {@code LOGIN} without user, or {@code CONEXION} if the storage fails
     */
    public List<Campeonato> historial(Usuario u) {
        exigirUsuario(u);
        List<Campeonato> todos = unico != null ? unico.historial().listar() : listarHistorial();
        return todos.stream().filter(c -> puedeVer(u, c.getPropietario())).toList();
    }

    /**
     * Deletes an archived championship of the organizer from the history.
     *
     * @param codigo championship code
     * @param u      signed-in organizer
     * @throws ReglaNegocioException with code {@code LOGIN} without user, {@code PERMISO} if the role cannot manage
     *                               or the championship belongs to another organizer, or if it is not in the history
     * @throws PersistenciaException if the storage rejects the deletion
     */
    public void eliminarDelHistorial(String codigo, Usuario u) throws PersistenciaException {
        exigirUsuario(u);
        if (!u.puede(Permiso.GESTIONAR_CAMPEONATO)) {
            throw new ReglaNegocioException("PERMISO", "Su rol (" + u.getRol().getNombre() + ") no puede eliminar del historial.");
        }
        if (unico != null) {
            unico.historial().eliminarDelHistorial(codigo);
            return;
        }
        Campeonato c = listarHistorial().stream().filter(x -> x.getCodigo().equals(codigo)).findFirst()
                .orElseThrow(() -> new ReglaNegocioException("No se encontró ese campeonato en el historial."));
        if (!esDueno(u, c.getPropietario())) {
            throw new ReglaNegocioException("PERMISO", "Ese campeonato del historial es de otro organizador.");
        }
        if (!historial.eliminar(codigo)) {
            throw new ReglaNegocioException("No se encontró ese campeonato en el historial.");
        }
    }

    /** A fan sees everything and an organizer only its own; single-championship mode has no owners. */
    private boolean puedeVer(Usuario u, int propietario) {
        return unico != null || u.getRol() != Rol.ORGANIZADOR || esDueno(u, propietario);
    }

    private boolean esDueno(Usuario u, int propietario) {
        return unico != null || (propietario > 0 && propietario == u.getId());
    }

    private static void exigirUsuario(Usuario u) {
        if (u == null) {
            throw new ReglaNegocioException("LOGIN", "Inicie sesión para continuar.");
        }
    }

    /** Finds the service of the active championship with that code, or fails with code {@code CAMPEONATO}. */
    private CampeonatoService buscar(String codigo) {
        if (unico != null) {
            unico.sincronizar();
            if (unico.hayCampeonato() && (codigo == null || codigo.equals(unico.getCampeonato().getCodigo()))) {
                return unico;
            }
            throw noEsta();
        }
        if (codigo == null || codigo.isBlank()) {
            throw new ReglaNegocioException("CAMPEONATO", "Elija un campeonato.");
        }
        return abierto(codigo).orElseThrow(GestorCampeonatos::noEsta);
    }

    private static ReglaNegocioException noEsta() {
        return new ReglaNegocioException("CAMPEONATO", "Ese campeonato ya no está en curso. Elija otro.");
    }

    /** Returns the open service of that championship synchronized with the storage, opening it if needed. */
    private Optional<CampeonatoService> abierto(String codigo) {
        for (CampeonatoService s : abiertos) {
            if (s.hayCampeonato() && s.getCampeonato().getCodigo().equals(codigo)) {
                s.sincronizar();
                if (s.hayCampeonato() && s.getCampeonato().getCodigo().equals(codigo)) {
                    return Optional.of(s);
                }
            }
        }
        olvidarVacios();
        CampeonatoService s = fabrica.crear(repositorios.abrir(codigo));
        try {
            s.cargarGuardado();
        } catch (PersistenciaException e) {
            throw new ReglaNegocioException("CONEXION", e.getMessage());
        }
        if (!s.hayCampeonato()) {
            return Optional.empty();
        }
        abiertos.add(s);
        return Optional.of(s);
    }

    private List<RepositorioCampeonatos.Activo> leerActivos() {
        try {
            return repositorios.activos();
        } catch (PersistenciaException e) {
            throw new ReglaNegocioException("CONEXION", e.getMessage());
        }
    }

    private List<Campeonato> listarHistorial() {
        try {
            return historial.listar();
        } catch (PersistenciaException e) {
            throw new ReglaNegocioException("CONEXION", e.getMessage());
        }
    }

    private static Resumen resumen(CampeonatoService s, String organizador) {
        Campeonato c = s.getCampeonato();
        String estado = c.isTerminado() ? "Terminado" : c.isIniciado() ? "En curso" : "Por iniciar";
        int jugados = (int) c.getPartidos().stream().filter(alphasport.model.Partido::isJugado).count();
        return new Resumen(c.getCodigo(), c.getNombreCampeonato(), c.getFormato(), estado, s.getMotor().describirEstado(),
                c.getPropietario(), organizador, c.getEquiposActivos().size(), jugados, c.getPartidos().size());
    }
}
