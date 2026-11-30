package alphasport.ui;

import alphasport.model.Campeonato;
import alphasport.model.Permiso;
import alphasport.model.Usuario;
import alphasport.persistence.PersistenciaException;
import alphasport.persistence.RepositorioCampeonatosEnMemoria;
import alphasport.persistence.RepositorioHistorial;
import alphasport.service.AutenticacionService;
import alphasport.service.CampeonatoService;
import alphasport.service.FotosService;
import alphasport.service.GestorCampeonatos;
import alphasport.service.NoticiasService;
import alphasport.service.ReglaNegocioException;
import alphasport.service.SesionService;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Entry point of both interfaces: finds the requested route, enforces its {@link Permiso}, synchronizes with the
 * database and hands the work to the route's module.
 * <p>
 * There are general routes ({@link RutasSesion}, {@link RutasPerfil}, {@link RutasCampeonatos},
 * {@link RutasNoticias}) and routes of one championship ({@link RutasCampeonato}, {@link RutasEquipos},
 * {@link RutasPartidos}, {@link RutasVotacion}) that work on the chosen championship, decided as follows:
 * <ol>
 * <li>the one the request asks for (the web sends it in the {@value ServidorWeb#CABECERA_CAMPEONATO} header);</li>
 * <li>otherwise, the last one chosen by this session ({@code campeonato/elegir}, or the one just created);</li>
 * <li>otherwise, the only one the user can see, if there is exactly one.</li>
 * </ol>
 * If none is left, {@code estado} answers {@code hay: false} ({@code elegir: true} when there are championships
 * to choose) and the other championship routes answer code {@code CAMPEONATO}; the first of several is never
 * picked. Who may see or change each championship is decided by {@link GestorCampeonatos}.
 * <p>
 * Each instance is a client with its own session token: the desktop uses one, and the web server one per request
 * through {@link #cliente(String, String)}. Services and routes are shared.
 */
public class ApiControlador {

    private record Espacio(CampeonatoService servicio, Presentador presentador, Rutas<Rutas.Consulta> consultas, Rutas<Rutas.Accion> acciones) {
    }

    /** State shared by every client: services, general routes and one route space per championship. */
    private static final class Compartido {
        final GestorCampeonatos gestor;
        final SesionService sesion;
        final NoticiasService noticias;
        final Supplier<FotosService> fotos;
        final Rutas<Rutas.Consulta> consultas = new Rutas<>();
        final Rutas<Rutas.Accion> acciones = new Rutas<>();
        // Routes of an empty championship: which routes exist, their permission, the catalog and the empty state.
        final Espacio plantilla;
        private final Map<CampeonatoService, Espacio> espacios = new IdentityHashMap<>();

        Compartido(GestorCampeonatos gestor, SesionService sesion, NoticiasService noticias, Supplier<FotosService> fotos) {
            this.gestor = gestor;
            this.sesion = sesion;
            this.noticias = noticias;
            this.fotos = fotos;
            this.plantilla = crearEspacio(new CampeonatoService(new RepositorioCampeonatosEnMemoria().nuevo(), HISTORIAL_VACIO));
            for (ModuloRutas modulo : List.of(new RutasSesion(sesion), new RutasPerfil(sesion), new RutasCampeonatos(gestor, plantilla.presentador()), new RutasNoticias())) {
                modulo.registrar(consultas, acciones);
            }
        }

        /** Returns a championship's route space, creating it once and dropping those left without a championship. */
        synchronized Espacio espacio(CampeonatoService servicio) {
            espacios.keySet().removeIf(s -> s != servicio && !s.hayCampeonato());
            return espacios.computeIfAbsent(servicio, Compartido::crearEspacio);
        }

        private static Espacio crearEspacio(CampeonatoService s) {
            Presentador presentador = new Presentador(s);
            Rutas<Rutas.Consulta> consultas = new Rutas<>();
            Rutas<Rutas.Accion> acciones = new Rutas<>();
            for (ModuloRutas modulo : List.of(new RutasCampeonato(s, presentador), new RutasEquipos(s.equipos()),
                    new RutasPartidos(s, presentador), new RutasVotacion(s.votacion(), presentador))) {
                modulo.registrar(consultas, acciones);
            }
            return new Espacio(s, presentador, consultas, acciones);
        }
    }

    // Empty history for the template space; nothing is ever stored in it.
    private static final RepositorioHistorial HISTORIAL_VACIO = new RepositorioHistorial() {
        @Override
        public void archivar(Campeonato campeonato) throws PersistenciaException {
            throw new PersistenciaException("Sin campeonato elegido.", null);
        }

        @Override
        public List<Campeonato> listar() {
            return List.of();
        }

        @Override
        public boolean eliminar(String codigo) {
            return false;
        }
    };

    private final Compartido c;
    // Session token of this client; null without session.
    private String token;
    // Championship code requested by this client; null means the one chosen in the session.
    private String pedido;

    /**
     * Creates a single-championship controller with its own session service.
     *
     * @param servicio      the only championship
     * @param autenticacion account sign-in and sign-up
     * @param noticias      news service
     */
    public ApiControlador(CampeonatoService servicio, AutenticacionService autenticacion, NoticiasService noticias) {
        this(servicio, new SesionService(autenticacion), noticias);
    }

    /**
     * Creates a single-championship controller with news kept in memory, for the tests.
     *
     * @param servicio      the only championship
     * @param autenticacion account sign-in and sign-up
     */
    public ApiControlador(CampeonatoService servicio, AutenticacionService autenticacion) {
        this(servicio, autenticacion, new NoticiasService(new alphasport.persistence.RepositorioNoticiasEnMemoria()));
    }

    /**
     * Creates a single-championship controller without owners, for the tests and the file storage.
     *
     * @param servicio the only championship
     * @param sesion   session service
     * @param noticias news service
     */
    public ApiControlador(CampeonatoService servicio, SesionService sesion, NoticiasService noticias) {
        this(new Compartido(GestorCampeonatos.unico(servicio), sesion, noticias, servicio::getFotos));
    }

    /**
     * Creates the controller for several active championships, each with its owner, as used with PostgreSQL.
     *
     * @param gestor   championship manager
     * @param sesion   session service
     * @param noticias news service
     * @param fotos    photo service
     */
    public ApiControlador(GestorCampeonatos gestor, SesionService sesion, NoticiasService noticias, FotosService fotos) {
        this(new Compartido(gestor, sesion, noticias, () -> fotos));
    }

    private ApiControlador(Compartido compartido) {
        this.c = compartido;
    }

    /**
     * Creates another client, such as a browser, with its own session and the shared services.
     *
     * @param token session token, or {@code null}
     * @return the new client
     */
    public ApiControlador cliente(String token) {
        return cliente(token, null);
    }

    /**
     * Creates another client with its session and the championship it asks for.
     *
     * @param token      session token, or {@code null}
     * @param campeonato requested championship code, or {@code null} for the one chosen in the session
     * @return the new client
     */
    public ApiControlador cliente(String token, String campeonato) {
        ApiControlador otro = new ApiControlador(c);
        otro.token = token;
        otro.pedido = campeonato == null || campeonato.isBlank() ? null : campeonato;
        return otro;
    }

    /**
     * Returns the session token of this client; it changes on sign-in and goes back to {@code null} on sign-out.
     *
     * @return the token, or {@code null}
     */
    public String getToken() {
        return token;
    }

    /**
     * Returns the news service of every championship, for the tests.
     *
     * @return the news service
     */
    public NoticiasService getNoticias() {
        return c.noticias;
    }

    /**
     * Runs a read-only query; routes that require a permission first load changes made by other programs.
     *
     * @param ruta route path
     * @return the JSON response
     * @throws ReglaNegocioException with code {@code LOGIN} or {@code PERMISO} if access is denied,
     *                               {@code CAMPEONATO} without championship, or if the route is unknown
     */
    public Map<String, Object> consultar(String ruta) {
        var general = c.consultas.buscar(ruta);
        if (general.isPresent()) {
            Rutas.Encontrada<Rutas.Consulta> e = general.get();
            if (e.ruta().permiso() != null) {
                exigir(e.ruta().permiso());
            }
            return e.ruta().manejador().atender(new Peticion(this, e.resto(), Map.of()));
        }
        Rutas.Encontrada<Rutas.Consulta> e = buscar(c.plantilla.consultas(), ruta, Permiso.VER);
        if (e.ruta().permiso() == null) {
            // The catalog does not belong to any championship.
            return e.ruta().manejador().atender(new Peticion(this, e.resto(), Map.of()));
        }
        exigir(e.ruta().permiso());
        Espacio espacio = ruta.equals("estado") ? null : espacio(e.ruta().permiso(), true);
        Rutas.Encontrada<Rutas.Consulta> propia = espacio == null ? e : espacio.consultas().buscar(ruta).orElseThrow();
        return propia.ruta().manejador().atender(new Peticion(this, propia.resto(), Map.of()));
    }

    /**
     * Runs an action: enforces the route permission (and ownership when it changes a championship) and works on
     * up-to-date data.
     *
     * @param ruta   route path
     * @param cuerpo JSON body
     * @return the JSON response
     * @throws ReglaNegocioException if access is denied, there is no championship, the route is unknown or a rule fails
     * @throws Exception             if the storage rejects the action
     */
    public Map<String, Object> ejecutar(String ruta, Map<String, Object> cuerpo) throws Exception {
        var general = c.acciones.buscar(ruta);
        if (general.isPresent()) {
            Rutas.Encontrada<Rutas.Accion> e = general.get();
            if (e.ruta().permiso() != null) {
                exigir(e.ruta().permiso());
            }
            return e.ruta().manejador().atender(new Peticion(this, e.resto(), cuerpo));
        }
        Rutas.Encontrada<Rutas.Accion> e = buscar(c.plantilla.acciones(), ruta, Permiso.GESTIONAR_CAMPEONATO);
        // Every action that changes data goes through this check.
        exigir(e.ruta().permiso());
        Espacio espacio = espacio(e.ruta().permiso(), true);
        Rutas.Encontrada<Rutas.Accion> propia = espacio.acciones().buscar(ruta).orElseThrow();
        try {
            return propia.ruta().manejador().atender(new Peticion(this, propia.resto(), cuerpo));
        } finally {
            recordar(espacio.servicio());
        }
    }

    /**
     * Finds the requested route. An unknown route still requires the highest permission before saying so, so the
     * existing routes cannot be discovered without permission.
     */
    private <A> Rutas.Encontrada<A> buscar(Rutas<A> rutas, String ruta, Permiso siNoExiste) {
        return rutas.buscar(ruta).orElseGet(() -> {
            exigir(siNoExiste);
            throw new ReglaNegocioException("Ruta desconocida: " + ruta);
        });
    }

    /**
     * Lists every action route with the permission it requires.
     *
     * @return route to permission, {@code null} for public routes
     */
    public Map<String, Permiso> permisosDeAcciones() {
        Map<String, Permiso> todas = new LinkedHashMap<>(c.acciones.permisos());
        todas.putAll(c.plantilla.acciones().permisos());
        return todas;
    }

    /**
     * Lists every query route with the permission it requires.
     *
     * @return route to permission, {@code null} for public routes
     */
    public Map<String, Permiso> permisosDeConsultas() {
        Map<String, Permiso> todas = new LinkedHashMap<>(c.consultas.permisos());
        todas.putAll(c.plantilla.consultas().permisos());
        return todas;
    }

    /**
     * Returns the championship code of this request, chosen as the class description explains. It checks no
     * permission; the manager does that when opening it.
     *
     * @return the code, or {@code null} if there is none
     */
    public String codigoElegido() {
        if (pedido != null) {
            return pedido;
        }
        Usuario u = getUsuarioActual();
        if (u == null) {
            return null;
        }
        String enSesion = c.sesion.elegido(token);
        if (enSesion != null) {
            return enSesion;
        }
        return c.gestor.porDefecto(u).filter(CampeonatoService::hayCampeonato).map(s -> s.getCampeonato().getCodigo()).orElse(null);
    }

    /**
     * Makes this client and its session work with the given championship.
     *
     * @param codigo championship code
     */
    void elegir(String codigo) {
        pedido = codigo;
        c.sesion.elegir(token, codigo);
    }

    /**
     * Forgets the given championship if it was the chosen one, because it finished, was deleted or is gone.
     *
     * @param codigo championship code, or {@code null}
     */
    void olvidarElegido(String codigo) {
        if (codigo != null && codigo.equals(pedido)) {
            pedido = null;
        }
        if (codigo != null && codigo.equals(c.sesion.elegido(token))) {
            c.sesion.elegir(token, null);
        }
    }

    /**
     * Opens the route space of this request's championship with the route permission: changing it requires
     * ownership, reading it only visibility. When {@code obligatorio} is set, no championship throws code
     * {@code CAMPEONATO}.
     */
    private Espacio espacio(Permiso permiso, boolean obligatorio) {
        Usuario u = getUsuarioActual();
        if (c.gestor.esUnico()) {
            CampeonatoService unico = c.gestor.porDefecto(u).orElseThrow();
            // Another program may have changed the database.
            unico.sincronizar();
            return c.espacio(unico);
        }
        String codigo = codigoElegido();
        if (codigo == null) {
            if (obligatorio) {
                throw new ReglaNegocioException("CAMPEONATO", "Elija un campeonato.");
            }
            return null;
        }
        boolean cambia = permiso == Permiso.GESTIONAR_CAMPEONATO || permiso == Permiso.MODERAR_NOTICIAS;
        try {
            return c.espacio(cambia ? c.gestor.paraGestionar(codigo, u) : c.gestor.paraLeer(codigo, u));
        } catch (ReglaNegocioException e) {
            if ("CAMPEONATO".equals(e.getCodigo())) {
                // No longer active: another one is chosen next time.
                olvidarElegido(codigo);
            }
            throw e;
        }
    }

    /** Remembers the championship after an action, since its code may change, or forgets it if it is gone. */
    private void recordar(CampeonatoService servicio) {
        c.gestor.olvidarVacios();
        if (c.gestor.esUnico()) {
            return;
        }
        if (servicio.hayCampeonato()) {
            String codigo = servicio.getCampeonato().getCodigo();
            if (!codigo.equals(codigoElegido())) {
                // Another format or the next season: the same championship with a new code.
                elegir(codigo);
            }
        } else {
            olvidarElegido(codigoElegido());
        }
    }

    /**
     * Returns the state of the chosen championship for the interface. Without championship it holds
     * {@code hay: false}, and {@code elegir: true} when the user has championships to choose.
     *
     * @return the state as JSON
     */
    public Map<String, Object> estado() {
        Espacio espacio;
        try {
            espacio = espacio(Permiso.VER, false);
        } catch (ReglaNegocioException e) {
            if (!"CAMPEONATO".equals(e.getCodigo()) && !"PERMISO".equals(e.getCodigo())) {
                throw e;
            }
            // The chosen one is gone or belongs to someone else (another account in the same tab): it is forgotten
            // and another is looked up. Only for the state; an action on it still answers the error.
            olvidarElegido(codigoElegido());
            espacio = espacio(Permiso.VER, false);
        }
        Map<String, Object> estado = new LinkedHashMap<>((espacio == null ? c.plantilla : espacio).presentador().estado());
        if (!c.gestor.esUnico()) {
            estado.put("elegir", espacio == null && getUsuarioActual() != null && !c.gestor.activos(getUsuarioActual()).isEmpty());
        }
        return estado;
    }

    /**
     * Returns the readable news: those of the chosen championship plus the general ones, or only the general ones
     * without championship.
     *
     * @return the news service for reading
     */
    NoticiasService noticiasParaLeer() {
        if (c.gestor.esUnico()) {
            return c.noticias;
        }
        try {
            Espacio espacio = espacio(Permiso.VER, false);
            return c.noticias.de(espacio == null ? "" : espacio.servicio().getCampeonato().getCodigo());
        } catch (ReglaNegocioException e) {
            if (!"CAMPEONATO".equals(e.getCodigo()) && !"PERMISO".equals(e.getCodigo())) {
                throw e;
            }
            // An empty code matches no championship, so only the general news remain.
            return c.noticias.de("");
        }
    }

    /**
     * Returns the news of the chosen championship for proposing and commenting; the user must be able to see it.
     *
     * @return the news service of the chosen championship
     * @throws ReglaNegocioException if there is no visible championship
     */
    NoticiasService noticiasParaParticipar() {
        return c.gestor.esUnico() ? c.noticias : c.noticias.de(espacio(Permiso.VER, true).servicio().getCampeonato().getCodigo());
    }

    /**
     * Returns the news of the chosen championship for moderation, only for its organizer.
     *
     * @return the news service of the chosen championship
     * @throws ReglaNegocioException if there is no championship or the user is not its owner
     */
    NoticiasService noticiasParaModerar() {
        return c.gestor.esUnico() ? c.noticias : c.noticias.de(espacio(Permiso.MODERAR_NOTICIAS, true).servicio().getCampeonato().getCodigo());
    }

    /**
     * Tells whether the user moderates the news of the chosen championship and so sees pending proposals.
     *
     * @return {@code true} if the user moderates them
     */
    boolean moderaNoticias() {
        if (!puede(Permiso.MODERAR_NOTICIAS)) {
            return false;
        }
        if (c.gestor.esUnico()) {
            return true;
        }
        try {
            return espacio(Permiso.MODERAR_NOTICIAS, false) != null;
        } catch (ReglaNegocioException e) {
            return false;
        }
    }

    /**
     * Returns the signed-in user.
     *
     * @return the user, or {@code null} if nobody is signed in
     */
    public Usuario getUsuarioActual() {
        return c.sesion.usuario(token);
    }

    /**
     * Checks that there is an open session.
     *
     * @throws ReglaNegocioException with code {@code LOGIN} if there is no session
     */
    public void exigirSesion() {
        c.sesion.exigirSesion(token);
    }

    /**
     * Checks that the session's role has the given permission.
     *
     * @param permiso required permission
     * @throws ReglaNegocioException with code {@code LOGIN} without session, or {@code PERMISO} if the role lacks it
     */
    public void exigir(Permiso permiso) {
        c.sesion.exigir(token, permiso);
    }

    /**
     * Checks that the user may change data.
     *
     * @throws ReglaNegocioException with code {@code LOGIN} without session, or {@code PERMISO} otherwise
     */
    public void exigirAdministrador() {
        exigir(Permiso.GESTIONAR_CAMPEONATO);
    }

    /**
     * Tells whether the session's role has the given permission.
     *
     * @param permiso permission to check
     * @return {@code true} if it has it
     */
    boolean puede(Permiso permiso) {
        return c.sesion.puede(token, permiso);
    }

    /**
     * Replaces this client's session with a new one, closing the previous session.
     *
     * @param nuevo new session token
     */
    void entrar(String nuevo) {
        c.sesion.cerrar(token);
        token = nuevo;
    }

    /** Closes this client's session and forgets the requested championship. */
    void salir() {
        c.sesion.cerrar(token);
        token = null;
        pedido = null;
    }

    /**
     * Returns the session data for the interface: user, role, role name, edit flag and permissions.
     *
     * @return the session as JSON, or {@code null} without session
     */
    public Map<String, Object> sesion() {
        Usuario u = c.sesion.usuario(token);
        return u == null ? null
                : Presentador.mapa("usuario", u.getNombre(), "rol", u.getRol().name(),
                        "rolNombre", u.getRol().getNombre(), "puedeEditar", u.puedeEditar(),
                        "permisos", u.getRol().getPermisos().stream().map(Permiso::name).sorted().toList());
    }

    /**
     * Builds the standard answer of an action: the message, the current state and the session.
     *
     * @param mensaje message for the user
     * @return the JSON response
     */
    public Map<String, Object> respuesta(String mensaje) {
        return Presentador.mapa("ok", true, "mensaje", mensaje, "estado", estado(), "sesion", sesion());
    }

    /**
     * File to download, used by {@link ServidorWeb} and the desktop.
     *
     * @param datos  file contents
     * @param tipo   media type
     * @param nombre suggested file name
     */
    public record Descarga(byte[] datos, String tipo, String nombre) {
    }

    /**
     * Builds the backup ({@code .dat}) of the chosen championship, only for its owning organizer
     * ({@link GestorCampeonatos#paraGestionar}); a fan or another organizer gets {@code PERMISO} even when calling
     * the route directly. The file holds the championship (teams, matches and anonymous per-device votes) and no
     * accounts, emails or passwords.
     *
     * @return the backup file
     * @throws ReglaNegocioException with code {@code PERMISO} if the user is not the owner, or if there are no teams
     * @throws Exception             if the backup cannot be written
     */
    public Descarga respaldo() throws Exception {
        if (getUsuarioActual() != null && !getUsuarioActual().puede(Permiso.GESTIONAR_CAMPEONATO)) {
            throw new ReglaNegocioException("PERMISO", "Solo el organizador del campeonato puede guardar o restaurar su copia de seguridad.");
        }
        exigir(Permiso.GESTIONAR_CAMPEONATO);
        CampeonatoService servicio = espacio(Permiso.GESTIONAR_CAMPEONATO, true).servicio();
        if (servicio.getCampeonato().getEquipos().isEmpty()) {
            throw new ReglaNegocioException("El campeonato todavía no tiene equipos: no hay nada que guardar en la copia de seguridad.");
        }
        return new Descarga(servicio.historial().respaldo(), "application/octet-stream", nombreArchivo(servicio) + ".dat");
    }

    /**
     * Exports the history of the chosen championship as text ({@code .txt}).
     *
     * @return the history file
     * @throws ReglaNegocioException if access is denied or no match has been played
     */
    public Descarga historialEnTexto() {
        exigir(Permiso.VER);
        CampeonatoService servicio = espacio(Permiso.VER, true).servicio();
        if (servicio.getCampeonato().getPartidos().stream().noneMatch(alphasport.model.Partido::isJugado)) {
            throw new ReglaNegocioException("Todavía no se ha jugado ningún partido: el historial está vacío y no hay nada que exportar.");
        }
        return new Descarga(servicio.historial().textoHistorial().getBytes(java.nio.charset.StandardCharsets.UTF_8), "text/plain; charset=utf-8",
                nombreArchivo(servicio) + ".txt");
    }

    /**
     * Opens a backup. With several championships it is added as one more of the organizer, replacing none; with a
     * single championship it replaces the current one, which stays in the history if it had matches.
     *
     * @param datos backup file contents
     * @return the JSON response
     * @throws ReglaNegocioException if the user may not manage championships
     * @throws Exception             if the file cannot be read or stored
     */
    public Map<String, Object> abrirRespaldo(byte[] datos) throws Exception {
        exigir(Permiso.GESTIONAR_CAMPEONATO);
        CampeonatoService servicio = c.gestor.abrirRespaldo(getUsuarioActual(), datos);
        if (!c.gestor.esUnico()) {
            elegir(servicio.getCampeonato().getCodigo());
        }
        return respuesta("Se abrió «" + servicio.getCampeonato().getNombreCampeonato() + "».");
    }

    /** Builds a file name from the championship name, keeping only letters, digits, {@code -} and {@code _}. */
    private static String nombreArchivo(CampeonatoService servicio) {
        String limpio = servicio.hayCampeonato() ? servicio.getCampeonato().getNombreCampeonato().trim().replaceAll("[^a-zA-Z0-9-_]+", "_") : "";
        return limpio.isEmpty() ? "campeonato" : limpio;
    }

    /**
     * Reads a player photo or team crest for {@code /api/foto/{nombre}}; any session is enough.
     *
     * @param nombre stored image name
     * @return the image bytes
     * @throws ReglaNegocioException with code {@code LOGIN} without session
     * @throws Exception             if the image cannot be read
     */
    public byte[] foto(String nombre) throws Exception {
        exigirSesion();
        return c.fotos.get().leerGuardada(nombre);
    }

    /**
     * Reads a news image for {@code /api/imagen/{nombre}}; images of pending proposals are shown only to
     * moderators.
     *
     * @param nombre stored image name
     * @return the image bytes
     * @throws ReglaNegocioException with code {@code LOGIN} without session
     * @throws Exception             if the image cannot be read or is not visible
     */
    public byte[] imagenNoticia(String nombre) throws Exception {
        exigirSesion();
        return c.noticias.imagen(nombre, puede(Permiso.MODERAR_NOTICIAS));
    }
}
