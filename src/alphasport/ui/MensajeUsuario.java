package alphasport.ui;

import alphasport.persistence.PersistenciaException;
import alphasport.service.ReglaNegocioException;

/**
 * Error messages for the user. Messages of business rules and of the database are already written for the user
 * and say what happened and what to do; any other error is a program fault, whose technical detail stays in the
 * console while the user gets a plain explanation.
 */
public final class MensajeUsuario {

    /** Message shown when something fails that is neither a rule nor the database. */
    public static final String INESPERADO = "No se pudo completar la acción por un problema del programa. "
            + "Intente de nuevo; si vuelve a pasar, avise al administrador del sistema.";

    private MensajeUsuario() {
    }

    /**
     * Chooses the text to show for an error.
     *
     * @param e error to describe
     * @return the rule or database message, or {@link #INESPERADO} for a program fault
     */
    public static String de(Throwable e) {
        if ((e instanceof ReglaNegocioException || e instanceof PersistenciaException) && e.getMessage() != null && !e.getMessage().isBlank()) {
            return e.getMessage();
        }
        return INESPERADO;
    }
}
