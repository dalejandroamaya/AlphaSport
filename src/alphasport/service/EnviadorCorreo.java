package alphasport.service;

/**
 * Sends the email verification code for {@link PerfilService}, which does not know how it is delivered. The only
 * implementation is {@link EnviadorCorreoDemostracion}; a real mail sender only needs to implement this interface.
 */
public interface EnviadorCorreo {

    /**
     * Sends the 6-digit code to the email address.
     *
     * @param correo destination email
     * @param codigo verification code
     */
    void enviarCodigo(String correo, String codigo);

    /**
     * Tells whether this is the demo sender, which sends no real email; the screens say so.
     *
     * @return {@code true} for the demo sender
     */
    default boolean esDemostracion() {
        return false;
    }
}
