package alphasport.service;

import alphasport.model.CuentaUsuario;
import alphasport.persistence.PersistenciaException;
import alphasport.persistence.RepositorioUsuarios;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * «Mi perfil» use cases: viewing and editing name and email, changing the password and verifying the email with
 * a code sent through an {@link EnviadorCorreo}. The account is always the session's one and the username never
 * changes. It applies the same rules as sign-up in {@link AutenticacionService}.
 */
public class PerfilService {

    /** Time a verification code stays valid. */
    public static final Duration VIGENCIA_CODIGO = Duration.ofMinutes(15);
    /** Failed attempts allowed per code. */
    public static final int MAXIMO_INTENTOS = 5;

    private final RepositorioUsuarios usuarios;
    private final VerificadorClaves verificador;
    private final EnviadorCorreo enviador;
    private final Clock reloj;
    private final SecureRandom azar = new SecureRandom();

    /**
     * Creates the service.
     *
     * @param usuarios    account storage
     * @param verificador password and code hashing
     * @param enviador    sender of verification codes
     * @param reloj       clock for code expiry
     */
    public PerfilService(RepositorioUsuarios usuarios, VerificadorClaves verificador, EnviadorCorreo enviador, Clock reloj) {
        this.usuarios = usuarios;
        this.verificador = verificador;
        this.enviador = enviador;
        this.reloj = reloj;
    }

    /**
     * Returns the profile data: username, name, email, role, whether the email is verified, whether a code is
     * pending and whether the sender is the demo one.
     *
     * @param usuario username of the session
     * @return the profile fields by name
     * @throws ReglaNegocioException with code {@code LOGIN} if the account does not exist
     * @throws PersistenciaException if the account cannot be read
     */
    public Map<String, Object> ver(String usuario) throws PersistenciaException {
        CuentaUsuario c = cuenta(usuario);
        RepositorioUsuarios.Verificacion v = usuarios.verificacion(c.usuario());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("usuario", c.usuario());
        m.put("nombre", c.nombre());
        m.put("correo", c.correo() == null ? "" : c.correo());
        m.put("rol", c.rol().getNombre());
        m.put("correoVerificado", v.correoVerificado());
        m.put("codigoPendiente", v.codigoHash() != null && v.venceEn() > reloj.millis());
        m.put("demostracion", enviador.esDemostracion());
        return m;
    }

    /**
     * Changes name and email. Changing the email requires the current password and leaves it unverified.
     *
     * @param usuario     username of the session
     * @param nombre      new display name
     * @param correo      new email
     * @param claveActual current password, required only when the email changes
     * @return the message for the user
     * @throws ReglaNegocioException if a field is invalid, the current password is missing or wrong, the email
     *                               belongs to another account, or with code {@code LOGIN} if the account does not exist
     * @throws PersistenciaException if the storage rejects the change
     */
    public String actualizarDatos(String usuario, String nombre, String correo, String claveActual) throws PersistenciaException {
        CuentaUsuario c = cuenta(usuario);
        String nombreLimpio = AutenticacionService.validarNombre(nombre);
        String correoLimpio = AutenticacionService.validarCorreo(correo);
        boolean otroCorreo = !correoLimpio.equals(RepositorioUsuarios.normalizar(c.correo()));
        if (otroCorreo) {
            exigirClaveActual(c, claveActual, "Para cambiar el correo escriba su contraseña actual.");
        }
        if (usuarios.actualizarDatos(c.usuario(), nombreLimpio, correoLimpio) == RepositorioUsuarios.Alta.CORREO_EN_USO) {
            throw new ReglaNegocioException("Ese correo ya está registrado en otra cuenta.");
        }
        return otroCorreo ? "Datos guardados. Su correo nuevo queda sin verificar: pida un código para verificarlo." : "Datos guardados.";
    }

    /**
     * Changes the password after checking the current one; the new one must meet the five rules and match its
     * confirmation.
     *
     * @param usuario      username of the session
     * @param claveActual  current password
     * @param nueva        new password
     * @param confirmacion new password typed again
     * @throws ReglaNegocioException if the current password is missing or wrong, the new one fails a rule or the
     *                               confirmation differs, or with code {@code LOGIN} if the account does not exist
     * @throws PersistenciaException if the storage rejects the change
     */
    public void cambiarClave(String usuario, String claveActual, String nueva, String confirmacion) throws PersistenciaException {
        CuentaUsuario c = cuenta(usuario);
        exigirClaveActual(c, claveActual, "Escriba su contraseña actual.");
        String limpia = AutenticacionService.validarClave(nueva, confirmacion);
        usuarios.cambiarClave(c.usuario(), verificador.hash(limpia));
    }

    /**
     * Creates a 6-digit code valid for {@link #VIGENCIA_CODIGO}, stores only its hash and sends it.
     *
     * @param usuario username of the session
     * @return the message for the user, which states demo mode when it applies
     * @throws ReglaNegocioException if the account has no email or it is already verified, or with code
     *                               {@code LOGIN} if the account does not exist
     * @throws PersistenciaException if the storage rejects the code
     */
    public String enviarCodigo(String usuario) throws PersistenciaException {
        CuentaUsuario c = cuenta(usuario);
        if (c.correo() == null || c.correo().isBlank()) {
            throw new ReglaNegocioException("Primero escriba su correo en «Mis datos».");
        }
        if (usuarios.verificacion(c.usuario()).correoVerificado()) {
            throw new ReglaNegocioException("Su correo ya está verificado.");
        }
        String codigo = String.format("%06d", azar.nextInt(1_000_000));
        usuarios.guardarCodigo(c.usuario(), verificador.hash(codigo), reloj.millis() + VIGENCIA_CODIGO.toMillis(), 0);
        enviador.enviarCodigo(c.correo(), codigo);
        return enviador.esDemostracion()
                ? "Modo demostración: no se envió un correo real. El código está en la consola del servidor (en el escritorio, en una ventana). Vence en 15 minutos."
                : "Le enviamos un código a " + c.correo() + ". Vence en 15 minutos.";
    }

    /**
     * Checks the verification code and marks the email as verified. A wrong code counts as an attempt; an
     * expired code or the last failed attempt discards it.
     *
     * @param usuario username of the session
     * @param codigo  code typed by the user
     * @throws ReglaNegocioException if the email is already verified, no code was requested, the code expired,
     *                               the attempts ran out or the code is wrong, or with code {@code LOGIN} if the
     *                               account does not exist
     * @throws PersistenciaException if the storage rejects the change
     */
    public void verificarCodigo(String usuario, String codigo) throws PersistenciaException {
        CuentaUsuario c = cuenta(usuario);
        RepositorioUsuarios.Verificacion v = usuarios.verificacion(c.usuario());
        if (v.correoVerificado()) {
            throw new ReglaNegocioException("Su correo ya está verificado.");
        }
        if (v.codigoHash() == null) {
            throw new ReglaNegocioException("Primero pida un código.");
        }
        if (reloj.millis() > v.venceEn()) {
            usuarios.guardarCodigo(c.usuario(), null, 0, 0);
            throw new ReglaNegocioException("El código venció. Pida uno nuevo.");
        }
        if (v.intentos() >= MAXIMO_INTENTOS) {
            usuarios.guardarCodigo(c.usuario(), null, 0, 0);
            throw new ReglaNegocioException("Agotó los " + MAXIMO_INTENTOS + " intentos. Pida un código nuevo.");
        }
        String escrito = codigo == null ? "" : codigo.trim();
        if (!escrito.matches("\\d{6}") || !verificador.coincide(escrito, v.codigoHash())) {
            int intentos = v.intentos() + 1;
            if (intentos >= MAXIMO_INTENTOS) {
                usuarios.guardarCodigo(c.usuario(), null, 0, 0);
                throw new ReglaNegocioException("Código incorrecto. Agotó los " + MAXIMO_INTENTOS + " intentos: pida un código nuevo.");
            }
            usuarios.guardarCodigo(c.usuario(), v.codigoHash(), v.venceEn(), intentos);
            int quedan = MAXIMO_INTENTOS - intentos;
            throw new ReglaNegocioException("Código incorrecto. Le " + (quedan == 1 ? "queda 1 intento." : "quedan " + quedan + " intentos."));
        }
        usuarios.marcarVerificado(c.usuario());
    }

    private CuentaUsuario cuenta(String usuario) throws PersistenciaException {
        return usuarios.buscar(usuario).orElseThrow(() -> new ReglaNegocioException("LOGIN", "Inicie sesión para continuar."));
    }

    private void exigirClaveActual(CuentaUsuario c, String clave, String siFalta) {
        if (clave == null || clave.isEmpty()) {
            throw new ReglaNegocioException(siFalta);
        }
        if (!verificador.coincide(clave, c.claveHash())) {
            throw new ReglaNegocioException("La contraseña actual no es correcta.");
        }
    }
}
