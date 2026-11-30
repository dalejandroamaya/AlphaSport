package alphasport.service;

import alphasport.model.Campeonato;
import alphasport.model.Gol;
import alphasport.model.Partido;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Championship-wide statistics across all phases: top scorers, assists, best defence and accumulated fair play.
 * Single-match statistics belong to the match detail. Like the standings, everything is recomputed from the
 * played matches, so correcting a match keeps it right; defence and fair play reuse the overall table of
 * {@link ResumenCampeonato}.
 */
public class EstadisticasCampeonato {

    /** Row of the scorers and assists tables: a player with goals and assists. */
    public static final class FilaJugador {

        private final int idJugador;
        private final String nombre;
        private final int dorsal;
        private final int idEquipo;
        private final String equipo;
        int goles;
        int asistencias;

        FilaJugador(int idJugador, String nombre, int dorsal, int idEquipo, String equipo) {
            this.idJugador = idJugador;
            this.nombre = nombre;
            this.dorsal = dorsal;
            this.idEquipo = idEquipo;
            this.equipo = equipo;
        }

        public int getIdJugador() {
            return idJugador;
        }

        public String getNombre() {
            return nombre;
        }

        public int getDorsal() {
            return dorsal;
        }

        public int getIdEquipo() {
            return idEquipo;
        }

        public String getEquipo() {
            return equipo;
        }

        public int getGoles() {
            return goles;
        }

        public int getAsistencias() {
            return asistencias;
        }
    }

    /**
     * A goal with the match where it was scored, used to review and correct goals.
     *
     * @param partido match
     * @param gol     goal
     */
    public record RegistroGol(Partido partido, Gol gol) {
    }

    /**
     * Row of the best-defence table: the overall table row plus clean sheets.
     *
     * @param fila           row of the overall table
     * @param vallasInvictas matches without conceding
     */
    public record FilaValla(FilaTabla fila, int vallasInvictas) {

        /**
         * Computes the goals conceded per match.
         *
         * @return the average, or {@code 0} without matches
         */
        public double promedio() {
            return fila.getJugados() == 0 ? 0 : fila.getGolesContra() / (double) fila.getJugados();
        }
    }

    private final Campeonato campeonato;
    private final List<FilaJugador> goleadores;
    private final List<FilaJugador> asistidores;
    private final List<RegistroGol> registroGoles = new ArrayList<>();
    private final List<FilaValla> valla;
    private final List<FilaTabla> fairPlay;
    private int golesSinAutor;

    /**
     * Computes every statistic from the played matches of the championship.
     *
     * @param campeonato championship
     */
    public EstadisticasCampeonato(Campeonato campeonato) {
        this.campeonato = campeonato;
        Map<Integer, FilaJugador> porJugador = new LinkedHashMap<>();
        Map<Integer, Integer> invictas = new LinkedHashMap<>();
        for (Partido p : campeonato.getPartidos()) {
            if (!p.isJugado()) {
                // As in the standings, a live match does not count yet.
                continue;
            }
            if (p.getGolesVisitante() == 0) {
                invictas.merge(p.getIdLocal(), 1, Integer::sum);
            }
            if (p.getGolesLocal() == 0) {
                invictas.merge(p.getIdVisitante(), 1, Integer::sum);
            }
            golesSinAutor += p.getGolesLocal() + p.getGolesVisitante() - p.getGoles().size();
            for (Gol g : p.getGoles()) {
                registroGoles.add(new RegistroGol(p, g));
                // An own goal does not count for the scorer.
                if (!g.isEnContra()) {
                    fila(porJugador, g.getIdAutor(), g.getNombreAutor(), g.getDorsalAutor(), g.getIdEquipo()).goles++;
                }
                if (g.tieneAsistencia()) {
                    fila(porJugador, g.getIdAsistente(), g.getNombreAsistente(), g.getDorsalAsistente(), g.getIdEquipo()).asistencias++;
                }
            }
        }
        this.goleadores = porJugador.values().stream().filter(f -> f.goles > 0)
                .sorted(Comparator.comparingInt(FilaJugador::getGoles).reversed()
                        .thenComparing(Comparator.comparingInt(FilaJugador::getAsistencias).reversed())
                        .thenComparing(FilaJugador::getNombre))
                .toList();
        this.asistidores = porJugador.values().stream().filter(f -> f.asistencias > 0)
                .sorted(Comparator.comparingInt(FilaJugador::getAsistencias).reversed()
                        .thenComparing(Comparator.comparingInt(FilaJugador::getGoles).reversed())
                        .thenComparing(FilaJugador::getNombre))
                .toList();

        List<FilaTabla> general = new ResumenCampeonato(campeonato).getTablaGeneral().stream()
                .filter(f -> f.getJugados() > 0).toList();
        // Best defence: fewest goals conceded per match (as the history award), then fewest in total.
        this.valla = general.stream().map(f -> new FilaValla(f, invictas.getOrDefault(f.getIdEquipo(), 0)))
                .sorted(Comparator.comparingDouble(FilaValla::promedio)
                        .thenComparingInt(v -> v.fila().getGolesContra())
                        .thenComparing(Comparator.comparingInt(FilaValla::vallasInvictas).reversed()))
                .toList();
        // Fair play: fewest points (yellow = 1, red = 3) per match, then fewest in total.
        this.fairPlay = general.stream()
                .sorted(Comparator.comparingDouble((FilaTabla f) -> f.getPuntosFairPlay() / (double) f.getJugados())
                        .thenComparingInt(FilaTabla::getPuntosFairPlay))
                .toList();
    }

    private FilaJugador fila(Map<Integer, FilaJugador> mapa, int id, String nombre, int dorsal, int idEquipoDelGol) {
        // The player's team is looked up in the squads; the goal's team is only a fallback.
        return mapa.computeIfAbsent(id, k -> {
            int idEquipo = equipoDe(id, idEquipoDelGol);
            return new FilaJugador(id, nombre, dorsal, idEquipo, campeonato.nombreDe(idEquipo));
        });
    }

    private int equipoDe(int idJugador, int porDefecto) {
        return campeonato.getEquipos().stream()
                .filter(e -> e.getJugadores().stream().anyMatch(j -> j.getId() == idJugador))
                .map(e -> e.getId()).findFirst().orElse(porDefecto);
    }

    /**
     * Returns the top scorers, most goals first.
     *
     * @return players with at least one goal
     */
    public List<FilaJugador> getGoleadores() {
        return goleadores;
    }

    /**
     * Returns the assist leaders, most assists first.
     *
     * @return players with at least one assist
     */
    public List<FilaJugador> getAsistidores() {
        return asistidores;
    }

    /**
     * Returns every recorded goal in fixture order.
     *
     * @return the goals with their matches
     */
    public List<RegistroGol> getRegistroGoles() {
        return registroGoles;
    }

    /**
     * Counts the goals in the scores that still have no scorer recorded, so the organizer can be warned.
     *
     * @return the goals without scorer
     */
    public int getGolesSinAutor() {
        return golesSinAutor;
    }

    /**
     * Returns the best-defence table.
     *
     * @return teams ordered by goals conceded per match
     */
    public List<FilaValla> getVallaMenosVencida() {
        return valla;
    }

    /**
     * Returns the fair-play table.
     *
     * @return teams ordered by card points per match
     */
    public List<FilaTabla> getFairPlay() {
        return fairPlay;
    }
}
