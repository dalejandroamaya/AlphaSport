package alphasport.model;

/**
 * Signed-in user with its {@link Rol}. It is immutable: the role does not change during the session.
 */
public final class Usuario {

    // Account id (usuarios.id), 0 when not from a stored account; it identifies a championship's owner.
    private final int id;
    private final String nombre;
    private final Rol rol;

    /**
     * Creates a user from a stored account.
     *
     * @param id     account id
     * @param nombre user name
     * @param rol    account role
     */
    public Usuario(int id, String nombre, Rol rol) {
        this.id = id;
        this.nombre = nombre;
        this.rol = rol;
    }

    /**
     * Creates a user that does not come from a stored account; its id is {@code 0}.
     *
     * @param nombre user name
     * @param rol    role
     */
    public Usuario(String nombre, Rol rol) {
        this(0, nombre, rol);
    }

    public int getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public Rol getRol() {
        return rol;
    }

    /**
     * Tells whether the user is an organizer.
     *
     * @return {@code true} for the organizer role
     */
    public boolean esOrganizador() {
        return rol == Rol.ORGANIZADOR;
    }

    /**
     * Tells whether the role may create, edit or delete data.
     *
     * @return {@code true} if it may
     */
    public boolean puedeEditar() {
        return rol.puedeEditar();
    }

    /**
     * Tells whether the role has the given permission.
     *
     * @param permiso permission to check
     * @return {@code true} if it has it
     */
    public boolean puede(Permiso permiso) {
        return rol.puede(permiso);
    }
}
