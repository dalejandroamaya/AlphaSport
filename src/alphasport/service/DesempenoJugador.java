package alphasport.service;

import alphasport.model.Partido;

/**
 * What a player did in a match, already counted; this is what every {@link ReglaPuntuacion} scores.
 *
 * @param portero        whether the player is a goalkeeper
 * @param titular        whether the player started the match
 * @param goles          goals scored, excluding own goals
 * @param asistencias    assists
 * @param amarillas      yellow cards
 * @param rojas          red cards
 * @param golesRecibidos goals scored by the opponent, used for goalkeepers
 */
public record DesempenoJugador(boolean portero, boolean titular, int goles, int asistencias, int amarillas, int rojas,
        int golesRecibidos) {

    /**
     * Counts the goals, assists and cards of a player in a match.
     *
     * @param p         match
     * @param idEquipo  team of the player
     * @param idJugador player identifier
     * @param portero   whether the player is a goalkeeper
     * @return the performance
     */
    public static DesempenoJugador de(Partido p, int idEquipo, int idJugador, boolean portero) {
        int goles = (int) p.getGoles().stream().filter(g -> !g.isEnContra() && g.getIdAutor() == idJugador).count();
        int asistencias = (int) p.getGoles().stream().filter(g -> g.getIdAsistente() == idJugador).count();
        int amarillas = (int) p.getTarjetas().stream().filter(t -> t.getIdJugador() == idJugador && !t.isRoja()).count();
        int rojas = (int) p.getTarjetas().stream().filter(t -> t.getIdJugador() == idJugador && t.isRoja()).count();
        return new DesempenoJugador(portero, p.getTitularesDe(idEquipo).contains(idJugador), goles, asistencias, amarillas, rojas,
                p.getGolesDe(p.getRival(idEquipo)));
    }
}
