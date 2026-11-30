package alphasport.model;

/**
 * Sign-in account, as stored by a {@link alphasport.persistence.RepositorioUsuarios} (in PostgreSQL, a row of the
 * {@code usuarios} table). {@link #comoUsuario()} turns it into the session's {@link Usuario}.
 *
 * @param usuario   sign-in name (username), in lower case
 * @param nombre    display name
 * @param correo    email in lower case, or {@code null} for accounts created before sign-up existed
 * @param rol       account role
 * @param claveHash password hash, never the password; see {@code alphasport.service.VerificadorClaves}
 * @param id        {@code usuarios.id}, or {@code 0} while the account is not stored
 */
public record CuentaUsuario(String usuario, String nombre, String correo, Rol rol, String claveHash, int id) {

    /**
     * Creates a new account without id; the repository assigns it when storing.
     *
     * @param usuario   sign-in name
     * @param nombre    display name
     * @param correo    email
     * @param rol       account role
     * @param claveHash password hash
     */
    public CuentaUsuario(String usuario, String nombre, String correo, Rol rol, String claveHash) {
        this(usuario, nombre, correo, rol, claveHash, 0);
    }

    /**
     * Creates an account without email, as the tests do.
     *
     * @param usuario   sign-in name
     * @param nombre    display name
     * @param rol       account role
     * @param claveHash password hash
     */
    public CuentaUsuario(String usuario, String nombre, Rol rol, String claveHash) {
        this(usuario, nombre, null, rol, claveHash, 0);
    }

    /**
     * Returns the same account with the given id.
     *
     * @param nuevoId stored id
     * @return the account with its id
     */
    public CuentaUsuario conId(int nuevoId) {
        return new CuentaUsuario(usuario, nombre, correo, rol, claveHash, nuevoId);
    }

    /**
     * Returns the session user with this account's id and role.
     *
     * @return the user
     */
    public Usuario comoUsuario() {
        return new Usuario(id, usuario, rol);
    }

    /** Hides the password hash when the account is printed in a message or a log. */
    @Override
    public String toString() {
        return "CuentaUsuario[id=" + id + ", usuario=" + usuario + ", rol=" + rol + "]";
    }
}
