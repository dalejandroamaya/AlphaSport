package alphasport.persistence;

/**
 * [REQ-07] A player's rating in a match, already computed by the service, ready to store through
 * {@link RepositorioCampeonato#guardarNotas}.
 *
 * @param idJugador       player id
 * @param notaSistema     system score
 * @param votos           number of public votes
 * @param promedioPublico public average
 * @param notaFinal       final score
 * @param mvp             whether the player was the match MVP
 */
public record NotaJugador(int idJugador, double notaSistema, int votos, double promedioPublico, double notaFinal, boolean mvp) {
}
