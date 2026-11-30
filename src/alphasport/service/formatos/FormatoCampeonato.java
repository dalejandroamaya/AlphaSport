package alphasport.service.formatos;

import alphasport.service.MotorCampeonato;
import alphasport.model.Campeonato;
import alphasport.model.Fase;
import alphasport.model.TipoFormato;

/**
 * Competition format: which phases a championship has and how it moves from one to the next. Each subclass
 * implements these rules and {@link MotorCampeonato} calls them without knowing the concrete format.
 */
public abstract class FormatoCampeonato {

    /**
     * Checks that the configuration and the number of teams suit this format.
     *
     * @param campeonato championship about to start
     * @return an error message for the user, or {@code null} if everything is valid
     */
    public abstract String validar(Campeonato campeonato);

    /**
     * Creates the first phase of the championship.
     *
     * @param campeonato championship about to start
     * @param motor      engine that builds the phases
     * @return the first phase
     */
    public abstract Fase crearPrimeraFase(Campeonato campeonato, MotorCampeonato motor);

    /**
     * Creates the phase that follows a finished one.
     *
     * @param campeonato          championship
     * @param motor               engine that builds the phases
     * @param indiceFaseTerminada index of the phase just finished
     * @return the next phase, or {@code null} if it was the last one and its winner is the champion
     */
    public abstract Fase crearSiguienteFase(Campeonato campeonato, MotorCampeonato motor, int indiceFaseTerminada);

    /**
     * Tells whether the format can reach a bracket phase (knockout or double elimination); otherwise the screens
     * hide the brackets section.
     *
     * @return {@code true} by default
     */
    public boolean usaLlaves() {
        return true;
    }

    /**
     * Creates the format for a format type.
     *
     * @param tipo format type
     * @return the matching format
     * @throws IllegalArgumentException for an unknown type
     */
    public static FormatoCampeonato crear(TipoFormato tipo) {
        switch (tipo) {
            case LIGA:
                return new FormatoLiga();
            case ELIMINACION_DIRECTA:
                return new FormatoEliminacionDirecta();
            case GRUPOS_Y_ELIMINATORIA:
                return new FormatoGruposEliminatoria();
            case TORNEO_CORTO:
                return new FormatoTorneoCorto();
            case SUIZO:
                return new FormatoSuizo();
            case DOBLE_ELIMINACION:
                return new FormatoDobleEliminacion();
            default:
                throw new IllegalArgumentException("Formato desconocido: " + tipo);
        }
    }
}
