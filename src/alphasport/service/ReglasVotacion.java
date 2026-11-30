package alphasport.service;

import alphasport.model.Campeonato;
import alphasport.model.Partido;
import alphasport.model.VotoJugador;
import alphasport.service.CalificacionesPartido.Votacion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * [REQ-07] Rules of the public vote: how long it lasts (set per match by the organizer), when it is open, how
 * it closes early and which votes are accepted. Ratings are computed separately by
 * {@link CalculadoraCalificaciones}. The web version mirrors these rules in
 * {@code web/js/service/reglasVotacion.js}.
 */
public final class ReglasVotacion {

    /** Duration in hours when the organizer does not choose another. */
    public static final int HORAS_POR_DEFECTO = Partido.HORAS_VOTACION_POR_DEFECTO;
    /** Shortest allowed duration in hours. */
    public static final int HORAS_MINIMO = 1;
    /** Longest allowed duration in hours (30 days). */
    public static final int HORAS_MAXIMO = 720;
    private static final long HORA_MS = 60L * 60 * 1000;

    private ReglasVotacion() {
    }

    /**
     * Computes when the vote closes: the match end plus the scheduled hours, or the earlier time at which the
     * organizer closed it.
     *
     * @param p match
     * @return closing time in milliseconds since 1970, or {@code 0} if the match has no end time
     */
    public static long cierraEn(Partido p) {
        if (p.getFinalizadoEn() <= 0) {
            return 0;
        }
        long programado = p.getFinalizadoEn() + p.getHorasVotacion() * HORA_MS;
        return cerradaAntes(p) ? Math.min(p.getVotacionCerradaEn(), programado) : programado;
    }

    /**
     * Tells whether the organizer closed the vote manually.
     *
     * @param p match
     * @return {@code true} if it was closed early
     */
    public static boolean cerradaAntes(Partido p) {
        return p.getVotacionCerradaEn() > 0;
    }

    /**
     * Returns the state of the vote at the given time.
     *
     * @param p     match
     * @param ahora time in milliseconds since 1970
     * @return the vote state
     */
    public static Votacion estado(Partido p, long ahora) {
        if (!p.isJugado()) {
            return Votacion.SIN_RESULTADO;
        }
        if (p.getFinalizadoEn() <= 0) {
            return Votacion.SIN_REGISTRO;
        }
        return ahora >= p.getFinalizadoEn() && ahora < cierraEn(p) ? Votacion.ABIERTA : Votacion.CERRADA;
    }

    /**
     * Tells whether a fan can vote now: the vote is open, the match was not a walkover and someone played.
     *
     * @param c     championship with the squads
     * @param p     match
     * @param ahora time in milliseconds since 1970
     * @return {@code true} if voting is possible
     */
    public static boolean abierta(Campeonato c, Partido p, long ahora) {
        return estado(p, ahora) == Votacion.ABIERTA && !p.isWalkover()
                && (!CalculadoraCalificaciones.participantes(c, p, p.getIdLocal()).isEmpty()
                || !CalculadoraCalificaciones.participantes(c, p, p.getIdVisitante()).isEmpty());
    }

    /**
     * Lists the matches with an open vote, the ones closing first at the top.
     *
     * @param c     championship
     * @param ahora time in milliseconds since 1970
     * @return the matches with an open vote
     */
    public static List<Partido> abiertas(Campeonato c, long ahora) {
        return c.getPartidos().stream().filter(p -> abierta(c, p, ahora))
                .sorted(Comparator.comparingLong(ReglasVotacion::cierraEn)).toList();
    }

    /**
     * Records the end time the first time the match becomes played, which opens the vote. Correcting the
     * result later does not move it; if the match stops being played, the vote is discarded with its votes.
     *
     * @param p     match
     * @param ahora time in milliseconds since 1970
     */
    public static void marcarFinal(Partido p, long ahora) {
        if (p.isJugado()) {
            if (p.getFinalizadoEn() <= 0) {
                p.setFinalizadoEn(ahora);
            }
        } else {
            p.setFinalizadoEn(0);
            p.setVotacionCerradaEn(0);
            p.getVotos().clear();
        }
    }

    /**
     * Changes how many hours the vote lasts, counted from the end of the match. It can be set before the match.
     * On a finished match it reopens the vote even if it had expired or was closed manually, so the new closing
     * time must be in the future. The same number of hours changes nothing.
     *
     * @param p     match
     * @param horas new duration in hours
     * @param ahora time in milliseconds since 1970
     * @throws ReglaNegocioException if the hours are outside {@link #HORAS_MINIMO}..{@link #HORAS_MAXIMO} or the
     *                               new closing time is already past
     */
    public static void programar(Partido p, int horas, long ahora) {
        if (horas < HORAS_MINIMO || horas > HORAS_MAXIMO) {
            throw new ReglaNegocioException("El tiempo de votación debe estar entre " + HORAS_MINIMO + " y " + HORAS_MAXIMO + " horas.");
        }
        if (horas == p.getHorasVotacion()) {
            return;
        }
        if (p.isJugado() && p.getFinalizadoEn() > 0 && p.getFinalizadoEn() + horas * HORA_MS <= ahora) {
            throw new ReglaNegocioException("El partido terminó hace más de " + horas + (horas == 1 ? " hora" : " horas")
                    + ": elija un tiempo mayor o use «Cerrar votación ahora».");
        }
        p.setHorasVotacion(horas);
        p.setVotacionCerradaEn(0);
    }

    /**
     * Closes the vote early: no more votes are accepted and the final rating becomes definitive.
     *
     * @param p     match
     * @param ahora time in milliseconds since 1970
     * @throws ReglaNegocioException if the vote is not open
     */
    public static void cerrar(Partido p, long ahora) {
        if (estado(p, ahora) != Votacion.ABIERTA) {
            throw new ReglaNegocioException("La votación de este partido no está abierta.");
        }
        p.setVotacionCerradaEn(ahora);
    }

    /**
     * Records a fan's votes. All of them are validated first, so if one is rejected none is stored: the vote
     * must be open, each player must have played the match, each rating must be an integer from 1 to 10 and the
     * device must not have rated that player before.
     *
     * @param c           championship with the squads
     * @param p           match
     * @param notas       player id to rating
     * @param dispositivo device that votes
     * @param ahora       time in milliseconds since 1970
     * @throws ReglaNegocioException with a message for the user when any of the rules fails
     */
    public static void votar(Campeonato c, Partido p, Map<Integer, Integer> notas, String dispositivo, long ahora) {
        if (dispositivo == null || !dispositivo.matches("[A-Za-z0-9-]{8,64}")) {
            throw new ReglaNegocioException("No se pudo identificar este dispositivo para registrar el voto.");
        }
        if (p.isWalkover()) {
            throw new ReglaNegocioException("Partido definido por W.O.: no hay jugadores que calificar.");
        }
        switch (estado(p, ahora)) {
            case SIN_RESULTADO -> throw new ReglaNegocioException("La votación se abre cuando el partido termina.");
            case SIN_REGISTRO -> throw new ReglaNegocioException("Este partido se jugó antes de existir las votaciones: solo tiene nota del sistema.");
            case CERRADA -> throw new ReglaNegocioException("La votación de este partido ya cerró.");
            case ABIERTA -> {
                // Voting is allowed.
            }
        }
        if (notas.isEmpty()) {
            throw new ReglaNegocioException("Elija la nota de al menos un jugador.");
        }
        List<VotoJugador> nuevos = new ArrayList<>();
        notas.forEach((idJugador, nota) -> {
            validar(c, p, idJugador, nota, dispositivo);
            nuevos.add(new VotoJugador(idJugador, nota, dispositivo, ahora));
        });
        p.getVotos().addAll(nuevos);
    }

    private static void validar(Campeonato c, Partido p, int idJugador, int nota, String dispositivo) {
        if (nota < VotoJugador.MINIMO || nota > VotoJugador.MAXIMO) {
            throw new ReglaNegocioException("La calificación debe ser un número entero del 1 al 10.");
        }
        if (!CalculadoraCalificaciones.participantes(c, p, p.getIdLocal()).contains(idJugador)
                && !CalculadoraCalificaciones.participantes(c, p, p.getIdVisitante()).contains(idJugador)) {
            throw new ReglaNegocioException("Ese jugador no participó en este partido.");
        }
        if (p.getVotos().stream().anyMatch(v -> v.getIdJugador() == idJugador && dispositivo.equals(v.getDispositivo()))) {
            throw new ReglaNegocioException("Ya calificó a este jugador en este partido desde este dispositivo.");
        }
    }
}
