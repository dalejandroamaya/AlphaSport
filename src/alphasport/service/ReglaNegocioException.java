package alphasport.service;

/**
 * Operation rejected by a business rule. The message is shown to the user and the code (for example
 * {@code REGLA}, {@code PERMISO}, {@code LOGIN}, {@code CAMPEONATO} or {@code CONEXION}) lets the screens react.
 */
public class ReglaNegocioException extends RuntimeException {

    private final String codigo;

    /**
     * Creates the exception with the generic code {@code REGLA}.
     *
     * @param mensaje message for the user
     */
    public ReglaNegocioException(String mensaje) {
        this("REGLA", mensaje);
    }

    /**
     * Creates the exception with a specific code.
     *
     * @param codigo  error code for the screens
     * @param mensaje message for the user
     */
    public ReglaNegocioException(String codigo, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
    }

    /**
     * Returns the error code.
     *
     * @return the code
     */
    public String getCodigo() {
        return codigo;
    }
}
