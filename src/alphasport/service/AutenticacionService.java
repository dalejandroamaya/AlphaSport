package alphasport.service;

import alphasport.model.CuentaUsuario;
import alphasport.model.Rol;
import alphasport.model.Usuario;
import alphasport.persistence.PersistenciaException;
import alphasport.persistence.RepositorioUsuarios;
import alphasport.persistence.RepositorioUsuariosEnMemoria;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Account sign-up and sign-in. Accounts come from a {@link RepositorioUsuarios}, so the service does not know
 * whether they live in memory or in the database, and passwords are stored and compared only as hashes through
 * a {@link VerificadorClaves}. It also holds the account rules (username, email and password) shared with the
 * screens and with {@code web/js/service/cuentas.js}, and exposes the {@link PerfilService} of the same accounts.
 */
public class AutenticacionService {

    /** Minimum username length. */
    public static final int USUARIO_MINIMO = 4;
    /** Maximum username length. */
    public static final int USUARIO_MAXIMO = 20;
    /** Help text shown under the username field (web and desktop); it states exactly these rules. */
    public static final String AYUDA_USUARIO = "De 4 a 20 caracteres: letras a-z sin tilde, números y . _ -. Empieza con letra, "
            + "no termina en . _ -, sin dos signos seguidos, no solo números. No se permiten: admin, administrador, root, "
            + "organizador, aficionado, visitante ni soporte.";
    /** Minimum display-name length. */
    public static final int NOMBRE_MINIMO = 2;
    /** Maximum display-name length. */
    public static final int NOMBRE_MAXIMO = 80;
    /** Maximum email length. */
    public static final int CORREO_MAXIMO = 254;
    /** Maximum length of the part before the {@code @}. */
    public static final int CORREO_LOCAL_MAXIMO = 64;
    /** Maximum length of each domain label. */
    public static final int CORREO_ETIQUETA_MAXIMA = 63;
    /** Minimum password length. */
    public static final int CLAVE_MINIMA = 8;
    /** Maximum password length. */
    public static final int CLAVE_MAXIMA = 128;

    private static final String SIGNOS_USUARIO = "._-";
    /** Usernames nobody can take, compared in lower case. */
    public static final java.util.Set<String> USUARIOS_RESERVADOS =
            java.util.Set.of("admin", "administrador", "root", "organizador", "aficionado", "visitante", "soporte");

    /**
     * Account rule (username or password) for the checklist shown while typing.
     *
     * @param texto  text shown in the list, for example {@code Una letra mayúscula}
     * @param falta  how the rule is named when it fails (for the password, inside {@code Falta: …})
     * @param cumple whether the text being typed meets the rule
     */
    public record Regla(String texto, String falta, boolean cumple) {
    }

    /**
     * Data sent by the sign-up screen.
     *
     * @param usuario      username
     * @param nombre       display name
     * @param correo       email
     * @param clave        password
     * @param confirmacion password confirmation
     * @param tipo         {@code ORGANIZADOR} or {@code AFICIONADO}; any other value is rejected
     */
    public record SolicitudRegistro(String usuario, String nombre, String correo, String clave, String confirmacion, String tipo) {

        /**
         * Describes the request without the passwords, so it can be printed in a message or a log.
         *
         * @return the username and account type
         */
        @Override
        public String toString() {
            return "SolicitudRegistro[usuario=" + usuario + ", tipo=" + tipo + "]";
        }
    }

    private final RepositorioUsuarios usuarios;
    private final VerificadorClaves verificador;
    // Hash of a password nobody uses: an unknown user costs the same work, so timing reveals nothing.
    private final String hashFicticio;
    private final PerfilService perfil;

    /**
     * Returns the profile service of the same accounts; verification codes go through the demo sender.
     *
     * @return the profile service
     */
    public PerfilService perfil() {
        return perfil;
    }

    /**
     * Creates the service.
     *
     * @param usuarios    account storage
     * @param verificador password hashing and comparison
     */
    public AutenticacionService(RepositorioUsuarios usuarios, VerificadorClaves verificador) {
        this.usuarios = usuarios;
        this.verificador = verificador;
        this.hashFicticio = verificador.hash(java.util.UUID.randomUUID().toString());
        this.perfil = new PerfilService(usuarios, verificador, new EnviadorCorreoDemostracion(), java.time.Clock.systemUTC());
    }

    /** Creates the service for the tests, with the in-memory demo accounts and PBKDF2. */
    public AutenticacionService() {
        this(RepositorioUsuariosEnMemoria.demostracion(), new ClavesPbkdf2());
    }

    /**
     * Signs in with username and password. Password strength is not checked, so older accounts still work, and
     * the error message is the same whether the user exists or not.
     *
     * @param usuario username, in any letter case
     * @param clave   password
     * @return the signed-in user
     * @throws ReglaNegocioException with code {@code LOGIN} if the credentials do not match
     * @throws PersistenciaException if the account cannot be read
     */
    public Usuario iniciarSesion(String usuario, String clave) throws PersistenciaException {
        Optional<CuentaUsuario> cuenta = usuarios.buscar(usuario);
        boolean coincide = verificador.coincide(clave == null ? "" : clave, cuenta.map(CuentaUsuario::claveHash).orElse(hashFicticio));
        if (cuenta.isEmpty() || !coincide) {
            throw new ReglaNegocioException("LOGIN", "Usuario o contraseña incorrectos.");
        }
        return cuenta.get().comoUsuario();
    }

    /**
     * Creates an Organizador or Aficionado account after validating every field; the password is stored only
     * as a hash.
     *
     * @param datos sign-up data
     * @return the new user, ready to open its session
     * @throws ReglaNegocioException with the first invalid field, or if the username or email is already in use
     * @throws PersistenciaException if the account cannot be stored or read back
     */
    public Usuario registrar(SolicitudRegistro datos) throws PersistenciaException {
        String usuario = validarUsuario(datos.usuario());
        String nombre = validarNombre(datos.nombre());
        String correo = validarCorreo(datos.correo());
        String clave = validarClave(datos.clave(), datos.confirmacion());
        Rol rol = validarTipo(datos.tipo());
        CuentaUsuario cuenta = new CuentaUsuario(usuario, nombre, correo, rol, verificador.hash(clave));
        switch (usuarios.crear(cuenta)) {
            case USUARIO_EN_USO -> throw new ReglaNegocioException("Ese nombre de usuario ya está en uso. Elija otro.");
            case CORREO_EN_USO -> throw new ReglaNegocioException("Ese correo ya está registrado. Inicie sesión o use otro correo.");
            case CREADA -> {
            }
        }
        // Read again to get its database id, which identifies the owner of its championships.
        return usuarios.buscar(usuario).orElseThrow(() -> new ReglaNegocioException("No se pudo leer la cuenta recien creada.")).comoUsuario();
    }

    /**
     * Validates and normalizes a username.
     *
     * @param texto username as typed
     * @return the username in lower case without surrounding spaces
     * @throws ReglaNegocioException naming every rule it fails
     */
    static String validarUsuario(String texto) {
        String usuario = RepositorioUsuarios.normalizar(texto);
        String problema = problemaUsuario(usuario);
        if (problema != null) {
            throw new ReglaNegocioException(problema);
        }
        return usuario;
    }

    /**
     * Evaluates the seven username rules for the live checklist of the sign-up screen, in the same order and
     * with the same texts as {@code cuentas.js}.
     *
     * @param texto username as typed
     * @return each rule with whether it is met
     */
    public static List<Regla> reglasUsuario(String texto) {
        String u = RepositorioUsuarios.normalizar(texto);
        boolean caracteres = !u.isEmpty(), seguidos = false, soloNumeros = !u.isEmpty();
        for (int i = 0; i < u.length(); i++) {
            char c = u.charAt(i);
            boolean signo = SIGNOS_USUARIO.indexOf(c) >= 0;
            caracteres &= letraONumero(c) || signo;
            seguidos |= signo && i > 0 && SIGNOS_USUARIO.indexOf(u.charAt(i - 1)) >= 0;
            soloNumeros &= c >= '0' && c <= '9';
        }
        return List.of(
                new Regla("De " + USUARIO_MINIMO + " a " + USUARIO_MAXIMO + " caracteres",
                        "El usuario debe tener de " + USUARIO_MINIMO + " a " + USUARIO_MAXIMO + " caracteres.",
                        u.length() >= USUARIO_MINIMO && u.length() <= USUARIO_MAXIMO),
                new Regla("Solo letras a-z sin tilde, números y . _ -",
                        "El usuario solo puede tener letras a-z sin tilde, números y los signos . _ -", caracteres),
                new Regla("Empieza con una letra", "El usuario debe empezar con una letra.",
                        !u.isEmpty() && u.charAt(0) >= 'a' && u.charAt(0) <= 'z'),
                new Regla("No termina en . _ -", "El usuario no puede terminar en punto, guion bajo ni guion.",
                        !u.isEmpty() && SIGNOS_USUARIO.indexOf(u.charAt(u.length() - 1)) < 0),
                new Regla("Sin dos signos seguidos", "El usuario no puede tener dos signos seguidos (por ejemplo «..» o «_-»).", !seguidos),
                new Regla("No es solo números", "El usuario no puede ser solo números.", !soloNumeros),
                new Regla("No es un nombre reservado", "Ese nombre de usuario está reservado. Elija otro.", !USUARIOS_RESERVADOS.contains(u)));
    }

    /**
     * Explains why a username is not valid.
     *
     * @param texto username as typed
     * @return the message of every failed rule, or {@code null} if it is valid
     */
    public static String problemaUsuario(String texto) {
        if (RepositorioUsuarios.normalizar(texto).isEmpty()) {
            return "Escriba un nombre de usuario.";
        }
        return problemas(reglasUsuario(texto));
    }

    /** Joins the messages of the failed rules, or returns {@code null} if all are met. */
    private static String problemas(List<Regla> reglas) {
        List<String> mensajes = reglas.stream().filter(r -> !r.cumple()).map(Regla::falta).toList();
        return mensajes.isEmpty() ? null : String.join(" ", mensajes);
    }

    /**
     * Validates a display name and collapses its spaces.
     *
     * @param texto name as typed
     * @return the cleaned name
     * @throws ReglaNegocioException if its length is outside {@link #NOMBRE_MINIMO}..{@link #NOMBRE_MAXIMO}
     */
    static String validarNombre(String texto) {
        String nombre = texto == null ? "" : texto.trim().replaceAll("\\s+", " ");
        if (nombre.length() < NOMBRE_MINIMO || nombre.length() > NOMBRE_MAXIMO) {
            throw new ReglaNegocioException("Escriba su nombre (entre " + NOMBRE_MINIMO + " y " + NOMBRE_MAXIMO + " caracteres).");
        }
        return nombre;
    }

    /**
     * Validates and normalizes an email address.
     *
     * @param texto email as typed
     * @return the email in lower case without surrounding spaces
     * @throws ReglaNegocioException with the first rule it fails, as described in {@link #problemaCorreo}
     */
    static String validarCorreo(String texto) {
        String correo = RepositorioUsuarios.normalizar(texto);
        String problema = problemaCorreo(correo);
        if (problema != null) {
            throw new ReglaNegocioException(problema);
        }
        return correo;
    }

    /**
     * Explains why an email is not valid, checking the rules one by one with the same texts as
     * {@code cuentas.js}: a single {@code @} and at most 254 characters; before the {@code @}, 1 to 64 letters,
     * digits and {@code . _ % + -} without a dot at either end or two in a row; after it, dot-separated labels of
     * 1 to 63 letters, digits or hyphens (no hyphen at either end) and a final extension of at least 2 letters.
     *
     * @param texto email as typed; it is lower-cased and trimmed first
     * @return the first failed rule, or {@code null} if the email is valid
     */
    public static String problemaCorreo(String texto) {
        String correo = RepositorioUsuarios.normalizar(texto);
        if (correo.isEmpty()) {
            return "Escriba su correo.";
        }
        if (correo.length() > CORREO_MAXIMO) {
            return "El correo no puede tener más de " + CORREO_MAXIMO + " caracteres.";
        }
        int arroba = correo.indexOf('@');
        if (arroba < 0) {
            return "Al correo le falta la @, por ejemplo nombre@correo.com.";
        }
        if (correo.indexOf('@', arroba + 1) >= 0) {
            return "El correo solo puede tener una @.";
        }
        String local = correo.substring(0, arroba);
        String dominio = correo.substring(arroba + 1);
        if (local.isEmpty()) {
            return "Falta el nombre antes de la @.";
        }
        if (local.length() > CORREO_LOCAL_MAXIMO) {
            return "El nombre antes de la @ no puede tener más de " + CORREO_LOCAL_MAXIMO + " caracteres.";
        }
        for (int i = 0; i < local.length(); i++) {
            char c = local.charAt(i);
            if (!letraONumero(c) && "._%+-".indexOf(c) < 0) {
                return "Antes de la @ solo se permiten letras sin tilde, números y los signos . _ % + -";
            }
        }
        if (local.startsWith(".") || local.endsWith(".")) {
            return "El nombre antes de la @ no puede empezar ni terminar en punto.";
        }
        if (local.contains("..")) {
            return "El nombre antes de la @ no puede tener puntos seguidos.";
        }
        if (dominio.isEmpty()) {
            return "Falta el dominio después de la @, por ejemplo correo.com.";
        }
        if (dominio.startsWith(".")) {
            return "El dominio no puede empezar con punto.";
        }
        if (dominio.endsWith(".")) {
            return "El dominio no puede terminar en punto.";
        }
        if (dominio.contains("..")) {
            return "El dominio no puede tener puntos seguidos.";
        }
        String[] etiquetas = dominio.split("\\.");
        if (etiquetas.length < 2) {
            return "Al dominio le falta la extensión, por ejemplo .com.";
        }
        for (String etiqueta : etiquetas) {
            if (etiqueta.length() > CORREO_ETIQUETA_MAXIMA) {
                return "Cada parte del dominio puede tener como máximo " + CORREO_ETIQUETA_MAXIMA + " caracteres.";
            }
            for (int i = 0; i < etiqueta.length(); i++) {
                char c = etiqueta.charAt(i);
                if (!letraONumero(c) && c != '-') {
                    return "El dominio solo puede tener letras sin tilde, números, guiones y puntos.";
                }
            }
            if (etiqueta.startsWith("-") || etiqueta.endsWith("-")) {
                return "Las partes del dominio no pueden empezar ni terminar en guion.";
            }
        }
        String extension = etiquetas[etiquetas.length - 1];
        if (extension.length() < 2 || !extension.chars().allMatch(c -> c >= 'a' && c <= 'z')) {
            return "La extensión del dominio (después del último punto) debe tener solo letras y al menos 2, por ejemplo .com.";
        }
        return null;
    }

    private static boolean letraONumero(char c) {
        return (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
    }

    /**
     * Validates a new password and its confirmation.
     *
     * @param clave        password
     * @param confirmacion confirmation typed again
     * @return the password
     * @throws ReglaNegocioException naming every missing rule, or if the confirmation differs
     */
    static String validarClave(String clave, String confirmacion) {
        String problema = problemaClave(clave);
        if (problema != null) {
            throw new ReglaNegocioException(problema);
        }
        if (!clave.equals(confirmacion)) {
            throw new ReglaNegocioException("Las contraseñas no coinciden.");
        }
        return clave;
    }

    private record RevisionClave(List<Regla> reglas, boolean espacios, boolean control, boolean larga) {
    }

    /**
     * Scans the password one code point at a time, as {@code cuentas.js} does, noting upper case, lower case,
     * digits, special characters (neither letter, digit nor space), spaces and control characters.
     */
    private static RevisionClave revisarClave(String clave) {
        String c = clave == null ? "" : clave;
        boolean mayuscula = false, minuscula = false, numero = false, especial = false, espacios = false, control = false;
        for (int i = 0; i < c.length(); ) {
            int cp = c.codePointAt(i);
            i += Character.charCount(cp);
            int tipo = Character.getType(cp);
            if (Character.isSpaceChar(cp) || Character.isWhitespace(cp)) {
                espacios = true;
            } else if (tipo == Character.CONTROL) {
                control = true;
            } else if (tipo == Character.UPPERCASE_LETTER) {
                mayuscula = true;
            } else if (tipo == Character.LOWERCASE_LETTER) {
                minuscula = true;
            } else if (tipo == Character.DECIMAL_DIGIT_NUMBER) {
                numero = true;
            } else if (!Character.isLetter(cp)) {
                especial = true;
            }
        }
        List<Regla> reglas = List.of(
                new Regla("Entre " + CLAVE_MINIMA + " y " + CLAVE_MAXIMA + " caracteres", "al menos " + CLAVE_MINIMA + " caracteres",
                        c.length() >= CLAVE_MINIMA && c.length() <= CLAVE_MAXIMA),
                new Regla("Una letra mayúscula", "una mayúscula", mayuscula),
                new Regla("Una letra minúscula", "una minúscula", minuscula),
                new Regla("Un número", "un número", numero),
                new Regla("Un carácter especial (por ejemplo ! # $ % *)", "un carácter especial", especial));
        return new RevisionClave(reglas, espacios, control, c.length() > CLAVE_MAXIMA);
    }

    /**
     * Evaluates the five password rules for the live checklist of the sign-up and profile screens.
     *
     * @param clave password as typed
     * @return each rule with whether it is met
     */
    public static List<Regla> reglasClave(String clave) {
        return revisarClave(clave).reglas();
    }

    /**
     * Explains why a password is not valid, naming everything that is missing (for example
     * {@code Falta: un número y un carácter especial.}) with the same texts as {@code cuentas.js}. The
     * confirmation is not checked.
     *
     * @param clave password as typed
     * @return the problems found, or {@code null} if the password is valid
     */
    public static String problemaClave(String clave) {
        RevisionClave r = revisarClave(clave);
        List<String> partes = new ArrayList<>();
        if (r.larga()) {
            partes.add("La contraseña no puede tener más de " + CLAVE_MAXIMA + " caracteres.");
        }
        if (r.espacios()) {
            partes.add("La contraseña no puede tener espacios.");
        }
        if (r.control()) {
            partes.add("La contraseña no puede tener caracteres de control.");
        }
        List<String> faltan = new ArrayList<>();
        for (Regla regla : r.reglas()) {
            if (!regla.cumple() && !(r.larga() && regla == r.reglas().get(0))) {
                faltan.add(regla.falta());
            }
        }
        if (!faltan.isEmpty()) {
            partes.add("Falta: " + enLista(faltan) + ".");
        }
        return partes.isEmpty() ? null : String.join(" ", partes);
    }

    /** Joins items as a Spanish list: {@code a}, {@code a y b}, {@code a, b y c}. */
    private static String enLista(List<String> cosas) {
        if (cosas.size() == 1) {
            return cosas.get(0);
        }
        return String.join(", ", cosas.subList(0, cosas.size() - 1)) + " y " + cosas.get(cosas.size() - 1);
    }

    /**
     * Converts the account type sent by the client; only these two values are accepted, so a client can never
     * obtain another role.
     *
     * @param tipo {@code ORGANIZADOR} or {@code AFICIONADO}
     * @return the matching role
     * @throws ReglaNegocioException for any other value
     */
    static Rol validarTipo(String tipo) {
        if (Rol.ORGANIZADOR.name().equals(tipo)) {
            return Rol.ORGANIZADOR;
        }
        if (Rol.AFICIONADO.name().equals(tipo)) {
            return Rol.AFICIONADO;
        }
        throw new ReglaNegocioException("Elija el tipo de cuenta: Organizador o Aficionado.");
    }
}
