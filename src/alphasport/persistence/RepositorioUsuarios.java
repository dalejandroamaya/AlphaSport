package alphasport.persistence;

import alphasport.model.CuentaUsuario;
import java.util.Optional;

/**
 * User accounts for sign-in and sign-up. The real version is
 * {@link alphasport.persistence.postgres.PostgresRepositorioUsuarios} (the {@code usuarios} table); the memory one
 * is for the tests, and {@link alphasport.service.AutenticacionService} does not know which it uses. Usernames and
 * emails are compared ignoring case and surrounding spaces.
 */
public interface RepositorioUsuarios {

    /** Result of {@link #crear}: the account was stored, or why not. */
    enum Alta {
        CREADA, USUARIO_EN_USO, CORREO_EN_USO
    }

    /**
     * Finds an account by username.
     *
     * @param usuario username
     * @return the account, or empty if it does not exist
     * @throws PersistenciaException if the storage fails
     */
    Optional<CuentaUsuario> buscar(String usuario) throws PersistenciaException;

    /**
     * Tells whether an account already uses that username.
     *
     * @param usuario username
     * @return {@code true} if it is taken
     * @throws PersistenciaException if the storage fails
     */
    boolean existeUsuario(String usuario) throws PersistenciaException;

    /**
     * Tells whether an account already uses that email.
     *
     * @param correo email
     * @return {@code true} if it is taken
     * @throws PersistenciaException if the storage fails
     */
    boolean existeCorreo(String correo) throws PersistenciaException;

    /**
     * Stores a new account if the username and email are free, checking and inserting in one step. It never
     * changes an existing account.
     *
     * @param cuenta account to store
     * @return {@code CREADA}, or which value is already taken
     * @throws PersistenciaException if the storage fails
     */
    Alta crear(CuentaUsuario cuenta) throws PersistenciaException;

    /**
     * Email verification state of an account, used by the profile screen.
     *
     * @param correoVerificado whether the email is verified
     * @param codigoHash       hash of the pending 6-digit code, or {@code null} if there is none
     * @param venceEn          code expiry in milliseconds since 1970 ({@code 0} if none)
     * @param intentos         failed attempts with the current code
     */
    record Verificacion(boolean correoVerificado, String codigoHash, long venceEn, int intentos) {

        /** State of an account without verification data. */
        public static final Verificacion NINGUNA = new Verificacion(false, null, 0, 0);
    }

    /**
     * Changes the account's display name and email; the username stays. A different email leaves the account
     * unverified and without a pending code.
     *
     * @param usuario username
     * @param nombre  new display name
     * @param correo  new email
     * @return {@code CORREO_EN_USO} if another account has that email (nothing changes), or {@code CREADA} if stored
     * @throws PersistenciaException if the storage fails
     */
    Alta actualizarDatos(String usuario, String nombre, String correo) throws PersistenciaException;

    /**
     * Stores the hash of the new password.
     *
     * @param usuario   username
     * @param claveHash password hash
     * @throws PersistenciaException if the storage fails
     */
    void cambiarClave(String usuario, String claveHash) throws PersistenciaException;

    /**
     * Stores the verification code, its expiry and the failed attempts; a {@code null} hash clears the code.
     *
     * @param usuario    username
     * @param codigoHash code hash, or {@code null}
     * @param venceEn    expiry in milliseconds since 1970
     * @param intentos   failed attempts
     * @throws PersistenciaException if the storage fails
     */
    void guardarCodigo(String usuario, String codigoHash, long venceEn, int intentos) throws PersistenciaException;

    /**
     * Returns the email verification state.
     *
     * @param usuario username
     * @return the state, or {@link Verificacion#NINGUNA} if the account does not exist
     * @throws PersistenciaException if the storage fails
     */
    Verificacion verificacion(String usuario) throws PersistenciaException;

    /**
     * Marks the email as verified and clears the code.
     *
     * @param usuario username
     * @throws PersistenciaException if the storage fails
     */
    void marcarVerificado(String usuario) throws PersistenciaException;

    /**
     * Normalizes a username or email as stored: trimmed and in lower case.
     *
     * @param texto username or email
     * @return the normalized text, or {@code ""} for {@code null}
     */
    static String normalizar(String texto) {
        return texto == null ? "" : texto.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
