package alphasport.model;

/**
 * How the matches of a {@link Fase} are organized.
 */
public enum TipoFase {
    /** Round robin in a single table. */
    LIGA,
    /** Several mini leagues; also used for quadrangulars. */
    GRUPOS,
    /** A single table with rounds paired by standings. */
    SUIZO,
    /** Single-elimination bracket. */
    ELIMINATORIA,
    /** Winners bracket plus losers bracket. */
    DOBLE_ELIMINACION
}
