package alphasport.persistence;

/**
 * Error while storing or reading data, whatever the storage medium. Every repository throws it, and its message
 * is meant for the user.
 */
public class PersistenciaException extends Exception {

    /**
     * Creates the exception.
     *
     * @param mensaje message for the user
     * @param causa   underlying error, or {@code null}
     */
    public PersistenciaException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
