package alphasport.service;

import alphasport.model.Partido;
import alphasport.persistence.PersistenciaException;

/**
 * Match use cases: saving the pre-match data or the result (validated by {@link ReglasPartido}), walkovers,
 * scheduling through {@link Cronograma} and the read-only {@link DetallePartido}. When a result is saved, the
 * ratings are updated in the same transaction by {@link VotacionService}.
 */
public class PartidosService {

    private final ContextoCampeonato ctx;
    private final VotacionService votacion;

    /**
     * Creates the service on the shared championship context.
     *
     * @param ctx      context of the active championship
     * @param votacion voting service that stores the ratings
     */
    public PartidosService(ContextoCampeonato ctx, VotacionService votacion) {
        this.ctx = ctx;
        this.votacion = votacion;
    }

    /**
     * Applies the edited match. If the change alters rounds already generated and was not confirmed, it fails
     * with code {@code CONFIRMAR} so the screen can ask.
     *
     * @param idPartido  match identifier
     * @param datos      edited copy of the match
     * @param confirmado whether the user accepted discarding later rounds
     * @throws ReglaNegocioException if there is no championship, the match does not exist, the date or data break a
     *                               rule, a knockout draw lacks penalties ({@code PENALES}), or confirmation is
     *                               needed ({@code CONFIRMAR})
     * @throws PersistenciaException if the storage rejects the change
     */
    public void guardarPartido(int idPartido, Partido datos, boolean confirmado) throws PersistenciaException {
        ctx.exigirCampeonato();
        Partido partido = ctx.buscarPartido(idPartido);
        // A walkover stops being one when what happened on the pitch is recorded.
        datos.setWalkover(datos.isWalkover() && datos.tieneResultadoDeWalkover());
        // Neither before the championship was created nor played in the future.
        Cronograma.validarFecha(ctx.campeonato(), datos, ctx.hoy());
        ReglasPartido.validar(ctx.campeonato(), partido, datos);
        if (datos.isJugado()) {
            boolean necesitaPenales = ctx.motor().requierePenales(partido, datos.getGolesLocal(), datos.getGolesVisitante());
            if (necesitaPenales && (!datos.tienePenales() || datos.getPenalesLocal() == datos.getPenalesVisitante())) {
                throw new ReglaNegocioException("PENALES", "Este partido de eliminación terminó empatado"
                        + (partido.getPierna() == 2 ? " en el global" : "")
                        + ": marque «Se definió por penales» y escriba un resultado sin empate.");
            }
            if (!necesitaPenales) {
                datos.setPenalesLocal(Partido.SIN_PENALES);
                datos.setPenalesVisitante(Partido.SIN_PENALES);
            }
        }
        boolean afecta = ctx.motor().afectaRondasPosteriores(partido, datos);
        if (afecta && !confirmado) {
            throw new ReglaNegocioException("CONFIRMAR", "Este cambio modifica quién clasifica o avanza.\n"
                    + "Las rondas y fases generadas después de este partido se borrarán y tendrá que volver a pulsar "
                    + "«Avanzar» para generarlas de nuevo.\n\n¿Desea continuar?");
        }
        ctx.motor().aplicarEdicion(partido, datos, afecta);
        // [REQ-07] Opens or discards the public vote.
        ReglasVotacion.marcarFinal(partido, ctx.ahora());
        ctx.enUnaTransaccion(() -> {
            ctx.guardar();
            votacion.guardarNotas(idPartido);
            return null;
        });
    }

    /**
     * Records a walkover in favour of one of the two teams and saves the match.
     *
     * @param idPartido  match identifier
     * @param datos      edited copy of the match
     * @param idGanador  team awarded the win
     * @param confirmado whether the user accepted discarding later rounds
     * @throws ReglaNegocioException if the winner is not in the match or any rule of {@link #guardarPartido} fails
     * @throws PersistenciaException if the storage rejects the change
     */
    public void darWalkover(int idPartido, Partido datos, int idGanador, boolean confirmado) throws PersistenciaException {
        ctx.exigirCampeonato();
        // The edited copy has no ids, so the home team is taken from the real match.
        Partido original = ctx.buscarPartido(idPartido);
        if (!original.involucra(idGanador)) {
            throw new ReglaNegocioException("El ganador del W.O. debe ser uno de los dos equipos del partido.");
        }
        MotorCampeonato.darWalkover(datos, original.getIdLocal(), idGanador, "W.O. a favor de " + ctx.campeonato().nombreDe(idGanador));
        guardarPartido(idPartido, datos, confirmado);
    }

    /**
     * Schedules date, time and venue for the pending matches with {@link Cronograma}.
     *
     * @param pedido scheduling options
     * @return the message for the user
     * @throws ReglaNegocioException if there is no championship, it has not started or the options are invalid
     * @throws PersistenciaException if the storage rejects the change
     */
    public String programar(Cronograma.Pedido pedido) throws PersistenciaException {
        ctx.exigirCampeonato();
        if (!ctx.campeonato().isIniciado()) {
            throw new ReglaNegocioException("Primero inicie el campeonato: así se genera el fixture que se va a programar.");
        }
        String mensaje = Cronograma.programar(ctx.campeonato(), pedido, ctx.hoy());
        ctx.guardar();
        return mensaje;
    }

    /**
     * Builds the read-only detail of a match: head to head, recent form and line-ups.
     *
     * @param idPartido match identifier
     * @return the match detail
     * @throws ReglaNegocioException if there is no championship, the match does not exist or the history cannot
     *                               be read ({@code CONEXION})
     */
    public DetallePartido detallePartido(int idPartido) {
        ctx.exigirCampeonato();
        return new DetallePartido(ctx.campeonato(), ctx.historialGuardado(), ctx.buscarPartido(idPartido));
    }
}
