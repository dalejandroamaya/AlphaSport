package alphasport.service;

import java.util.List;

/**
 * [REQ-07] Ratings of the players of a match, as returned by {@link CalculadoraCalificaciones#calcular} and
 * turned into JSON by the presenter. It is never stored: it is recomputed on every query from the goals, cards,
 * line-ups and votes, so it always matches what was recorded.
 *
 * @param votacion                state of the public vote
 * @param cierraEn                closing time of the vote in milliseconds, or {@code 0} without end time
 * @param motivoSinCalificaciones why there are no ratings, or {@code ""} if there are
 * @param local                   home players, starters first
 * @param visitante               away players, starters first
 * @param idMvp                   player id of the match MVP, or {@code 0} without ratings
 */
public record CalificacionesPartido(Votacion votacion, long cierraEn, String motivoSinCalificaciones,
        List<Calificacion> local, List<Calificacion> visitante, int idMvp) {

    /** State of the public vote. */
    public enum Votacion {
        /** The match has no final result yet, so there are no ratings. */
        SIN_RESULTADO,
        /** Within the scheduled time: fans can vote. */
        ABIERTA,
        /** Time expired or the organizer closed it: the final rating is definitive. */
        CERRADA,
        /** Match played before ratings existed (no end time): system rating only. */
        SIN_REGISTRO
    }

    /**
     * Rating of one player.
     *
     * @param idJugador       player identifier
     * @param idEquipo        team identifier
     * @param nombre          player name
     * @param dorsal          shirt number
     * @param posicion        playing position
     * @param foto            stored photo name, or empty
     * @param portero         whether the player is a goalkeeper
     * @param titular         whether the player started
     * @param goles           goals
     * @param asistencias     assists
     * @param amarillas       yellow cards
     * @param rojas           red cards
     * @param golesRecibidos  goals conceded, for goalkeepers
     * @param notaSistema     rating computed by the system
     * @param desglose        explanation of the system rating, line by line
     * @param votos           number of public votes
     * @param promedioPublico average public vote, or {@code 0} without votes
     * @param notaFinal       final rating
     * @param mvp             whether the player is the match MVP
     * @param miVoto          vote cast from the requesting device, or {@code 0}
     */
    public record Calificacion(int idJugador, int idEquipo, String nombre, int dorsal, String posicion, String foto,
            boolean portero, boolean titular, int goles, int asistencias, int amarillas, int rojas,
            int golesRecibidos, double notaSistema, List<String> desglose, int votos, double promedioPublico,
            double notaFinal, boolean mvp, int miVoto) {
    }

    /**
     * Tells whether at least one player was rated.
     *
     * @return {@code true} if there are ratings
     */
    public boolean disponible() {
        return !local.isEmpty() || !visitante.isEmpty();
    }
}