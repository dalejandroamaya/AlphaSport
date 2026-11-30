package alphasport.service;

import alphasport.model.Partido;
import alphasport.persistence.NotaJugador;
import alphasport.persistence.PersistenciaException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * [REQ-07] Player ratings and the public vote: casting votes, scheduling and closing the vote and storing the
 * ratings. The rules live in {@link ReglasVotacion} and the ratings are computed by
 * {@link CalculadoraCalificaciones}; the championship is shared through {@link ContextoCampeonato}.
 */
public class VotacionService {

    private final ContextoCampeonato ctx;

    /**
     * Creates the service on the shared championship context.
     *
     * @param ctx context of the active championship
     */
    public VotacionService(ContextoCampeonato ctx) {
        this.ctx = ctx;
    }

    /**
     * Saves the ratings of a match as computed by {@link CalculadoraCalificaciones}.
     *
     * @param idPartido identifier of the match whose ratings are saved
     * @throws PersistenciaException if the database rejects the save
     */
    void guardarNotas(int idPartido) throws PersistenciaException {
        CalificacionesPartido c = calificaciones(idPartido, null);
        List<NotaJugador> notas = new ArrayList<>();
        for (List<CalificacionesPartido.Calificacion> lado : List.of(c.local(), c.visitante())) {
            for (CalificacionesPartido.Calificacion n : lado) {
                notas.add(new NotaJugador(n.idJugador(), n.notaSistema(), n.votos(), n.promedioPublico(), n.notaFinal(), n.mvp()));
            }
        }
        ctx.persistir(() -> ctx.repositorio().guardarNotas(idPartido, notas));
    }

    /**
     * [REQ-07] Computes the ratings of a match.
     *
     * @param idPartido   identifier of the match
     * @param dispositivo device that asks, used to show its own votes; may be {@code null}
     * @return the ratings of both teams
     * @throws ReglaNegocioException if there is no championship or the match does not exist
     */
    public CalificacionesPartido calificaciones(int idPartido, String dispositivo) {
        ctx.exigirCampeonato();
        return CalculadoraCalificaciones.calcular(ctx.campeonato(), ctx.buscarPartido(idPartido), ctx.ahora(), dispositivo);
    }

    /**
     * [REQ-07] Records a fan's vote (1 to 10) for one player, following {@link ReglasVotacion#votar}.
     *
     * @param idPartido   identifier of the match
     * @param idJugador   identifier of the player
     * @param valor       rating from 1 to 10
     * @param dispositivo device that votes
     * @return the updated ratings of the match
     * @throws ReglaNegocioException if there is no championship, the match does not exist or the vote is not allowed
     * @throws PersistenciaException if the database rejects the save
     */
    public CalificacionesPartido votarJugador(int idPartido, int idJugador, int valor, String dispositivo) throws PersistenciaException {
        return votarJugadores(idPartido, Map.of(idJugador, valor), dispositivo);
    }

    /**
     * [REQ-07] Records a fan's votes for several players; either all of them are saved or none.
     *
     * @param idPartido   identifier of the match
     * @param notas       player id to rating from 1 to 10
     * @param dispositivo device that votes
     * @return the updated ratings of the match
     * @throws ReglaNegocioException if there is no championship, the match does not exist or a vote is not allowed
     * @throws PersistenciaException if the database rejects the save
     */
    public CalificacionesPartido votarJugadores(int idPartido, Map<Integer, Integer> notas, String dispositivo) throws PersistenciaException {
        ctx.exigirCampeonato();
        ReglasVotacion.votar(ctx.campeonato(), ctx.buscarPartido(idPartido), notas, dispositivo, ctx.ahora());
        ctx.enUnaTransaccion(() -> {
            ctx.guardar();
            guardarNotas(idPartido);
            return null;
        });
        return calificaciones(idPartido, dispositivo);
    }

    /**
     * [REQ-07] Lists the matches the public can rate right now, the ones closing first at the top.
     *
     * @return the matches with an open vote, or an empty list without championship
     */
    public List<Partido> votacionesAbiertas() {
        return ctx.campeonato() == null ? List.of() : ReglasVotacion.abiertas(ctx.campeonato(), ctx.ahora());
    }

    /**
     * [REQ-07] Tells whether the public can rate the match right now.
     *
     * @param partido match to check
     * @return {@code true} if its vote is open
     */
    public boolean votacionAbierta(Partido partido) {
        return ReglasVotacion.abierta(ctx.campeonato(), partido, ctx.ahora());
    }

    /**
     * [REQ-07] Sets how many hours the vote lasts on the copy being edited; the match editor saves it.
     *
     * @param datos copy of the match being edited
     * @param horas duration of the vote in hours
     */
    public void programarVotacion(Partido datos, int horas) {
        ReglasVotacion.programar(datos, horas, ctx.ahora());
    }

    /**
     * [REQ-07] Closes the vote of a match before its scheduled end.
     *
     * @param idPartido identifier of the match
     * @throws ReglaNegocioException if there is no championship, the match does not exist or its vote cannot be closed
     * @throws PersistenciaException if the database rejects the save
     */
    public void cerrarVotacion(int idPartido) throws PersistenciaException {
        ctx.exigirCampeonato();
        ReglasVotacion.cerrar(ctx.buscarPartido(idPartido), ctx.ahora());
        ctx.guardar();
    }
}
