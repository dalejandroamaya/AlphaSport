package alphasport.service;

import alphasport.model.Permiso;
import alphasport.model.Usuario;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Open sessions: each browser, or the desktop, has its own, identified by an unguessable random token. It tells
 * who signed in, with which role and whether each action is allowed; checking the password is done by
 * {@link AutenticacionService}. A session expires after {@link #DURACION} without use.
 */
public class SesionService {

    /** Idle time after which the user must sign in again. */
    public static final Duration DURACION = Duration.ofHours(12);

    private record Abierta(Usuario usuario, Instant vence) {
    }

    private final AutenticacionService autenticacion;
    private final Clock reloj;
    private final SecureRandom azar = new SecureRandom();
    private final Map<String, Abierta> sesiones = new ConcurrentHashMap<>();
    // Championship chosen by each session: token to code.
    private final Map<String, String> elegidos = new ConcurrentHashMap<>();

    /**
     * Creates the service with the system clock.
     *
     * @param autenticacion account sign-in and sign-up
     */
    public SesionService(AutenticacionService autenticacion) {
        this(autenticacion, Clock.systemUTC());
    }

    /**
     * Creates the service with the given clock.
     *
     * @param autenticacion account sign-in and sign-up
     * @param reloj         clock for session expiry
     */
    public SesionService(AutenticacionService autenticacion, Clock reloj) {
        this.autenticacion = autenticacion;
        this.reloj = reloj;
    }

    /**
     * Checks the password and opens a session.
     *
     * @param nombre username
     * @param clave  password
     * @return the session token
     * @throws ReglaNegocioException with code {@code LOGIN} if the username or password does not match
     * @throws alphasport.persistence.PersistenciaException if the account cannot be read
     */
    public String iniciar(String nombre, String clave) throws alphasport.persistence.PersistenciaException {
        return abrir(autenticacion.iniciarSesion(nombre, clave));
    }

    /**
     * Returns the profile service of the same accounts.
     *
     * @return the profile service
     */
    public PerfilService perfil() {
        return autenticacion.perfil();
    }

    /**
     * Creates the account and opens its session, so the user enters right after signing up.
     *
     * @param datos sign-up data
     * @return the session token
     * @throws ReglaNegocioException if a field is invalid or the username or email is already in use
     * @throws alphasport.persistence.PersistenciaException if the account cannot be stored
     */
    public String registrar(AutenticacionService.SolicitudRegistro datos) throws alphasport.persistence.PersistenciaException {
        return abrir(autenticacion.registrar(datos));
    }

    private String abrir(Usuario usuario) {
        Instant ahora = reloj.instant();
        // Drops expired sessions.
        sesiones.values().removeIf(s -> !s.vence().isAfter(ahora));
        elegidos.keySet().retainAll(sesiones.keySet());
        byte[] bytes = new byte[32];
        azar.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sesiones.put(token, new Abierta(usuario, ahora.plus(DURACION)));
        return token;
    }

    /**
     * Remembers the championship chosen by this session, used when a request does not name one. Does nothing
     * without an open session.
     *
     * @param token  session token
     * @param codigo championship code, or {@code null} to forget it
     */
    public void elegir(String token, String codigo) {
        if (token == null || usuario(token) == null) {
            return;
        }
        if (codigo == null) {
            elegidos.remove(token);
        } else {
            elegidos.put(token, codigo);
        }
    }

    /**
     * Returns the championship last chosen by this session.
     *
     * @param token session token
     * @return the championship code, or {@code null} if none was chosen
     */
    public String elegido(String token) {
        return token == null ? null : elegidos.get(token);
    }

    /**
     * Closes a session and forgets its chosen championship.
     *
     * @param token session token; {@code null} is ignored
     */
    public void cerrar(String token) {
        if (token != null) {
            elegidos.remove(token);
            sesiones.remove(token);
        }
    }

    /**
     * Returns the user of a session and renews its expiry.
     *
     * @param token session token
     * @return the user, or {@code null} if the token is unknown or the session expired
     */
    public Usuario usuario(String token) {
        if (token == null) {
            return null;
        }
        Instant ahora = reloj.instant();
        Abierta s = sesiones.computeIfPresent(token, (t, abierta) -> abierta.vence().isAfter(ahora)
                ? new Abierta(abierta.usuario(), ahora.plus(DURACION)) : null);
        return s == null ? null : s.usuario();
    }

    /**
     * Tells whether the session's user has a permission.
     *
     * @param token   session token
     * @param permiso permission to check
     * @return {@code true} if there is a session and its role has the permission
     */
    public boolean puede(String token, Permiso permiso) {
        Usuario u = usuario(token);
        return u != null && u.puede(permiso);
    }

    /**
     * Returns the user of an open session.
     *
     * @param token session token
     * @return the user
     * @throws ReglaNegocioException with code {@code LOGIN} if there is no session or it expired
     */
    public Usuario exigirSesion(String token) {
        Usuario u = usuario(token);
        if (u == null) {
            throw new ReglaNegocioException("LOGIN", "Inicie sesión para continuar.");
        }
        return u;
    }

    /**
     * Returns the user of an open session whose role has the permission.
     *
     * @param token   session token
     * @param permiso required permission
     * @return the user
     * @throws ReglaNegocioException with code {@code LOGIN} without session, or {@code PERMISO} if the role lacks it
     */
    public Usuario exigir(String token, Permiso permiso) {
        Usuario u = exigirSesion(token);
        if (!u.puede(permiso)) {
            throw new ReglaNegocioException("PERMISO", "Su rol (" + u.getRol().getNombre() + ") no puede " + permiso.getAccion() + ".");
        }
        return u;
    }
}
