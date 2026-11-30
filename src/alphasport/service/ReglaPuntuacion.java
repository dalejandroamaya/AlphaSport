package alphasport.service;

import java.util.List;

/**
 * Turns what a player did in a match into points. Each set of rules is an implementation, such as the match
 * rating {@link PuntuacionNotaPartido}, so new scoring schemes need no change in {@link CalculadoraCalificaciones}.
 */
public interface ReglaPuntuacion {

    /**
     * Scores a player's performance.
     *
     * @param desempeno what the player did in the match
     * @param desglose  list that receives the line-by-line explanation shown to the user, for example
     *                  {@code Gol ×2: +2.0}
     * @return the points
     */
    double puntuar(DesempenoJugador desempeno, List<String> desglose);
}
