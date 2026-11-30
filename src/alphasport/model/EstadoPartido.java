package alphasport.model;

/**
 * State of a {@link Partido}; only {@link #JUGADO} matches count in the tables.
 */
public enum EstadoPartido {
    PENDIENTE("Pendiente"),
    /** Being played: live score, cards and substitutions that do not count in the table yet. */
    EN_JUEGO("En juego"),
    JUGADO("Jugado"),
    APLAZADO("Aplazado"),
    SUSPENDIDO("Suspendido");

    private final String texto;

    EstadoPartido(String texto) {
        this.texto = texto;
    }

    @Override
    public String toString() {
        return texto;
    }
}
