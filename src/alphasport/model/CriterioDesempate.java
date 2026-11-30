package alphasport.model;

/**
 * Criteria that order teams tied on points. The order in which they apply is set per championship in
 * {@link ConfiguracionTorneo}.
 */
public enum CriterioDesempate {
    DIFERENCIA_GOLES("Diferencia de goles"),
    GOLES_A_FAVOR("Mayor numero de goles a favor"),
    ENFRENTAMIENTO_DIRECTO("Enfrentamiento directo entre los empatados"),
    PARTIDOS_GANADOS("Mayor numero de partidos ganados"),
    FAIR_PLAY("Juego limpio (amarilla = 1 pt, roja = 3 pts; gana el que tenga menos)"),
    SORTEO("Sorteo");

    private final String descripcion;

    CriterioDesempate(String descripcion) {
        this.descripcion = descripcion;
    }

    public String getDescripcion() {
        return descripcion;
    }

    @Override
    public String toString() {
        return descripcion;
    }
}
