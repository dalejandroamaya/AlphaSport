package alphasport.service;

import alphasport.model.Campeonato;
import alphasport.model.Cambio;
import alphasport.model.Equipo;
import alphasport.model.Gol;
import alphasport.model.Jugador;
import alphasport.model.Partido;
import alphasport.model.Tarjeta;
import alphasport.model.VotoJugador;
import alphasport.service.CalificacionesPartido.Calificacion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * [REQ-07] Rates the players of a match with a hybrid approach:
 * <ol>
 * <li><b>System rating</b>: a {@link ReglaPuntuacion} scores each {@link DesempenoJugador}; by default
 * {@link PuntuacionNotaPartido} (base 6.0 adjusted by goals, assists, cards and clean sheet, from 1.0 to 10.0).</li>
 * <li><b>Public vote</b>: while the vote is open, each fan rates each player from 1 to 10 once per device
 * (see {@link ReglasVotacion}).</li>
 * <li><b>Final rating</b>: the system rating without votes; otherwise (system + public average) / 2, rounded to
 * one decimal. The MVP is the player with the highest final rating.</li>
 * </ol>
 * The result is a {@link CalificacionesPartido}. The web version mirrors it in
 * {@code web/js/service/calificaciones.js}.
 */
public final class CalculadoraCalificaciones {

    private CalculadoraCalificaciones() {
    }

    /**
     * Rates the players of a match with the default scoring rules.
     *
     * @param campeonato  championship the match belongs to
     * @param partido     match to rate
     * @param ahora       current time in milliseconds, used to decide whether the vote is open
     * @param dispositivo device that asks, used to show its own votes; may be {@code null}
     * @return the ratings of both teams, the vote state and the MVP
     */
    public static CalificacionesPartido calcular(Campeonato campeonato, Partido partido, long ahora, String dispositivo) {
        return calcular(campeonato, partido, ahora, dispositivo, PuntuacionNotaPartido.REGLAS);
    }

    /**
     * Rates the players of a match with the given scoring rules for the system rating.
     *
     * @param campeonato  championship the match belongs to
     * @param partido     match to rate
     * @param ahora       current time in milliseconds
     * @param dispositivo device that asks; may be {@code null}
     * @param reglas      rules that compute the system rating
     * @return the ratings of both teams, the vote state and the MVP
     */
    public static CalificacionesPartido calcular(Campeonato campeonato, Partido partido, long ahora, String dispositivo,
            ReglaPuntuacion reglas) {
        String motivo = "";
        List<Calificacion> local = List.of();
        List<Calificacion> visitante = List.of();
        if (!partido.isJugado()) {
            motivo = "Las calificaciones aparecen cuando el partido termina.";
        } else if (partido.isWalkover()) {
            motivo = "Partido definido por W.O.: no se jugó, así que no hay calificaciones.";
        } else {
            local = calificar(campeonato, partido, partido.getIdLocal(), dispositivo, reglas);
            visitante = calificar(campeonato, partido, partido.getIdVisitante(), dispositivo, reglas);
            if (local.isEmpty() && visitante.isEmpty()) {
                motivo = "No se registró quién jugó (XI inicial, cambios, goles ni tarjetas): no hay a quién calificar.";
            }
        }
        int idMvp = mvp(local, visitante);
        return new CalificacionesPartido(ReglasVotacion.estado(partido, ahora), ReglasVotacion.cierraEn(partido), motivo,
                marcarMvp(local, idMvp), marcarMvp(visitante, idMvp), idMvp);
    }

    /**
     * Returns who played for the team: starters, substitutes who came on and, in case the starting eleven was
     * not recorded, anyone with a goal, an assist or a card. Players no longer in the squad are left out because
     * they cannot be shown or rated.
     *
     * @param c        championship with the squads
     * @param p        match
     * @param idEquipo team identifier
     * @return the player ids in that order
     */
    static Set<Integer> participantes(Campeonato c, Partido p, int idEquipo) {
        Set<Integer> ids = new LinkedHashSet<>(p.getTitularesDe(idEquipo));
        for (Cambio x : p.getCambios()) {
            if (x.getIdEquipo() == idEquipo) {
                ids.add(x.getIdEntra());
            }
        }
        for (Gol g : p.getGoles()) {
            int equipoAutor = g.isEnContra() ? p.getRival(g.getIdEquipo()) : g.getIdEquipo();
            if (equipoAutor == idEquipo) {
                ids.add(g.getIdAutor());
            }
            if (g.getIdEquipo() == idEquipo && g.getIdAsistente() != Gol.SIN_ASISTENCIA) {
                ids.add(g.getIdAsistente());
            }
        }
        for (Tarjeta t : p.getTarjetas()) {
            if (t.getIdEquipo() == idEquipo) {
                ids.add(t.getIdJugador());
            }
        }
        Equipo equipo = c.buscarEquipo(idEquipo);
        ids.removeIf(id -> equipo == null || equipo.getJugadores().stream().noneMatch(j -> j.getId() == id));
        return ids;
    }

    private static List<Calificacion> calificar(Campeonato c, Partido p, int idEquipo, String dispositivo, ReglaPuntuacion reglas) {
        Equipo equipo = c.buscarEquipo(idEquipo);
        List<Calificacion> lista = new ArrayList<>();
        for (int id : participantes(c, p, idEquipo)) {
            Jugador j = equipo.getJugadores().stream().filter(x -> x.getId() == id).findFirst().orElseThrow();
            DesempenoJugador d = DesempenoJugador.de(p, idEquipo, id, DetallePartido.grupo(j) == 0);
            List<String> desglose = new ArrayList<>();
            double nota = reglas.puntuar(d, desglose);
            List<VotoJugador> votos = p.getVotos().stream().filter(v -> v.getIdJugador() == id).toList();
            double promedio = votos.stream().mapToInt(VotoJugador::getValor).average().orElse(0);
            double notaFinal = votos.isEmpty() ? nota : PuntuacionNotaPartido.redondear((nota + promedio) / 2);
            int miVoto = dispositivo == null ? 0 : votos.stream().filter(v -> dispositivo.equals(v.getDispositivo()))
                    .mapToInt(VotoJugador::getValor).findFirst().orElse(0);
            lista.add(new Calificacion(id, idEquipo, j.getNombre(), j.getDorsal(), j.getPosicion(), j.getFoto(), d.portero(),
                    d.titular(), d.goles(), d.asistencias(), d.amarillas(), d.rojas(), d.portero() ? d.golesRecibidos() : 0, nota,
                    List.copyOf(desglose), votos.size(), PuntuacionNotaPartido.redondear(promedio), notaFinal, false, miVoto));
        }
        // Starters first, then substitutes; within each group by line (goalkeeper to attack) and shirt number.
        lista.sort(Comparator.comparing((Calificacion x) -> !x.titular()).thenComparingInt(x -> Jugador.lineaDe(x.posicion()))
                .thenComparingInt(Calificacion::dorsal));
        return lista;
    }

    /**
     * Picks the MVP: highest final rating; ties go to more goals, more assists, better system rating, starter
     * over substitute, home team and lowest shirt number. Returns 0 if nobody played.
     */
    private static int mvp(List<Calificacion> local, List<Calificacion> visitante) {
        List<Calificacion> todos = new ArrayList<>(local);
        todos.addAll(visitante);
        return todos.stream().min(Comparator.comparingDouble((Calificacion x) -> -x.notaFinal())
                .thenComparingInt(x -> -x.goles())
                .thenComparingInt(x -> -x.asistencias())
                .thenComparingDouble(x -> -x.notaSistema())
                .thenComparing(x -> !x.titular())
                .thenComparingInt(x -> local.contains(x) ? 0 : 1)
                .thenComparingInt(Calificacion::dorsal))
                .map(Calificacion::idJugador).orElse(0);
    }

    private static List<Calificacion> marcarMvp(List<Calificacion> lista, int idMvp) {
        return lista.stream().map(x -> x.idJugador() != idMvp ? x
                : new Calificacion(x.idJugador(), x.idEquipo(), x.nombre(), x.dorsal(), x.posicion(), x.foto(), x.portero(),
                        x.titular(), x.goles(), x.asistencias(), x.amarillas(), x.rojas(), x.golesRecibidos(),
                        x.notaSistema(), x.desglose(), x.votos(), x.promedioPublico(), x.notaFinal(), true, x.miVoto()))
                .toList();
    }
}