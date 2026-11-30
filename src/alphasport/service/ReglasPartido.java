package alphasport.service;

import alphasport.model.Cambio;
import alphasport.model.Campeonato;
import alphasport.model.Equipo;
import alphasport.model.Gol;
import alphasport.model.Jugador;
import alphasport.model.Partido;
import alphasport.model.Tarjeta;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Football rules a match must meet before it is saved: starting eleven, cards, substitutions and goals. This is
 * the single source of these rules; the service applies them to everything that arrives from the desktop or the
 * web, and the screens only help to avoid mistakes.
 */
public final class ReglasPartido {

    /** Players who start a match. */
    public static final int TITULARES = 11;
    /** Highest accepted minute: 90 plus extra time and stoppage time. */
    public static final int MINUTO_MAXIMO = 130;

    private ReglasPartido() {
    }

    /**
     * Returns the starters a team needs: eleven, or the whole squad if it has fewer players.
     *
     * @param equipo team
     * @return the number of starters required
     */
    public static int titularesNecesarios(Equipo equipo) {
        return Math.min(TITULARES, equipo.getJugadores().size());
    }

    /**
     * Checks the edited data of a match.
     *
     * @param c       championship with the squads
     * @param partido stored match, which defines the teams
     * @param datos   edited data to save
     * @throws ReglaNegocioException with the first problem found in the line-ups, cards, substitutions or goals
     */
    public static void validar(Campeonato c, Partido partido, Partido datos) {
        Map<Integer, Set<Integer>> validos = jugadoresValidos(c, partido);
        titulares(c, partido, datos, validos);
        tarjetas(c, partido, datos, validos);
        cambios(c, partido, datos, validos);
        goles(c, partido, datos, validos);
        cantidadDeGoles(c, partido, datos);
    }

    /**
     * Lists, per team, who may appear in the match: its squad plus anyone already recorded in it, so a player who
     * later left the team does not block corrections.
     */
    private static Map<Integer, Set<Integer>> jugadoresValidos(Campeonato c, Partido partido) {
        Map<Integer, Set<Integer>> validos = new HashMap<>();
        for (int idEquipo : new int[]{partido.getIdLocal(), partido.getIdVisitante()}) {
            Set<Integer> ids = new HashSet<>(partido.getTitularesDe(idEquipo));
            Equipo e = c.buscarEquipo(idEquipo);
            if (e != null) {
                e.getJugadores().forEach(j -> ids.add(j.getId()));
            }
            validos.put(idEquipo, ids);
        }
        partido.getTarjetas().forEach(t -> agregar(validos, t.getIdEquipo(), t.getIdJugador()));
        partido.getCambios().forEach(x -> {
            agregar(validos, x.getIdEquipo(), x.getIdSale());
            agregar(validos, x.getIdEquipo(), x.getIdEntra());
        });
        partido.getGoles().forEach(g -> {
            agregar(validos, g.isEnContra() ? partido.getRival(g.getIdEquipo()) : g.getIdEquipo(), g.getIdAutor());
            if (g.tieneAsistencia()) {
                agregar(validos, g.getIdEquipo(), g.getIdAsistente());
            }
        });
        return validos;
    }

    private static void agregar(Map<Integer, Set<Integer>> validos, int idEquipo, int idJugador) {
        Set<Integer> ids = validos.get(idEquipo);
        if (ids != null) {
            ids.add(idJugador);
        }
    }

    private static boolean juega(Map<Integer, Set<Integer>> validos, int idEquipo, int idJugador) {
        return validos.containsKey(idEquipo) && validos.get(idEquipo).contains(idJugador);
    }

    private static void minuto(int minuto, int desde, String que) {
        if (minuto < desde || minuto > MINUTO_MAXIMO) {
            throw new ReglaNegocioException("El minuto " + que + " debe estar entre 1 y " + MINUTO_MAXIMO + ".");
        }
    }

    /** Checks each starting eleven: from its squad, without repeats and complete; an unchanged eleven is not rechecked. */
    private static void titulares(Campeonato c, Partido partido, Partido datos, Map<Integer, Set<Integer>> validos) {
        for (int idEquipo : new int[]{partido.getIdLocal(), partido.getIdVisitante()}) {
            List<Integer> xi = idEquipo == partido.getIdLocal() ? datos.getTitularesLocal() : datos.getTitularesVisitante();
            if (xi.isEmpty() || xi.equals(partido.getTitularesDe(idEquipo))) {
                continue;
            }
            Equipo equipo = c.buscarEquipo(idEquipo);
            for (int id : xi) {
                if (!juega(validos, idEquipo, id)) {
                    throw new ReglaNegocioException("Uno de los titulares de " + equipo.getNombreEquipo() + " no está en su plantilla.");
                }
            }
            if (new HashSet<>(xi).size() != xi.size()) {
                throw new ReglaNegocioException("En el XI inicial de " + equipo.getNombreEquipo() + " hay un jugador repetido.");
            }
            int necesarios = titularesNecesarios(equipo);
            if (xi.size() != necesarios) {
                throw new ReglaNegocioException("El XI inicial de " + equipo.getNombreEquipo() + " debe tener " + necesarios
                        + " jugadores (tiene " + xi.size() + ").");
            }
        }
    }

    private static void tarjetas(Campeonato c, Partido partido, Partido datos, Map<Integer, Set<Integer>> validos) {
        for (Tarjeta t : datos.getTarjetas()) {
            if (!partido.involucra(t.getIdEquipo())) {
                throw new ReglaNegocioException("Una de las tarjetas es de un equipo que no juega este partido.");
            }
            if (!juega(validos, t.getIdEquipo(), t.getIdJugador())) {
                throw new ReglaNegocioException("La tarjeta de " + t.getNombreJugador() + " es de un jugador que no está en "
                        + c.nombreDe(t.getIdEquipo()) + ".");
            }
            minuto(t.getMinuto(), 0, "de la tarjeta");
        }
        dobleAmarilla(datos.getTarjetas());
    }

    /**
     * Checks that each player has at most one red and two yellow cards, and that two yellows come with their red,
     * since a second yellow is a sending-off and the screens record it as a red.
     */
    static void dobleAmarilla(List<Tarjeta> tarjetas) {
        Map<Integer, List<Tarjeta>> porJugador = new HashMap<>();
        tarjetas.forEach(t -> porJugador.computeIfAbsent(t.getIdJugador(), k -> new ArrayList<>()).add(t));
        for (List<Tarjeta> delJugador : porJugador.values()) {
            String nombre = delJugador.get(0).getNombreJugador();
            long rojas = delJugador.stream().filter(Tarjeta::isRoja).count();
            long amarillas = delJugador.size() - rojas;
            if (rojas > 1) {
                throw new ReglaNegocioException(nombre + " ya fue expulsado en este partido: tiene más de una roja.");
            }
            if (amarillas > 2) {
                throw new ReglaNegocioException(nombre + " tiene " + amarillas + " amarillas: con la segunda ya queda expulsado.");
            }
            if (amarillas == 2 && rojas == 0) {
                throw new ReglaNegocioException(nombre + " tiene dos amarillas: la segunda es expulsión. Regístrela como roja.");
            }
        }
    }

    /**
     * Checks the substitutions in minute order: the player going off is on the pitch, the one coming on is a
     * substitute, and nobody who went off comes back.
     */
    private static void cambios(Campeonato c, Partido partido, Partido datos, Map<Integer, Set<Integer>> validos) {
        List<Cambio> cambios = new ArrayList<>(datos.getCambios());
        for (Cambio x : cambios) {
            if (!partido.involucra(x.getIdEquipo())) {
                throw new ReglaNegocioException("Uno de los cambios es de un equipo que no juega este partido.");
            }
            minuto(x.getMinuto(), 1, "del cambio");
            if (!juega(validos, x.getIdEquipo(), x.getIdSale()) || !juega(validos, x.getIdEquipo(), x.getIdEntra())) {
                throw new ReglaNegocioException("Uno de los cambios es de un jugador que no está en " + c.nombreDe(x.getIdEquipo()) + ".");
            }
            if (x.getIdSale() == x.getIdEntra()) {
                throw new ReglaNegocioException("En un cambio el jugador que sale y el que entra deben ser distintos.");
            }
        }
        cambios.sort(Comparator.comparingInt(Cambio::getMinuto));
        Map<Integer, List<Integer>> xi = Map.of(partido.getIdLocal(), datos.getTitularesLocal(),
                partido.getIdVisitante(), datos.getTitularesVisitante());
        Map<Integer, Set<Integer>> enCancha = new HashMap<>();
        xi.forEach((idEquipo, ids) -> enCancha.put(idEquipo, new HashSet<>(ids)));
        Set<Integer> salieron = new HashSet<>();
        Set<Integer> entraron = new HashSet<>();
        for (Cambio x : cambios) {
            if (xi.get(x.getIdEquipo()).isEmpty()) {
                throw new ReglaNegocioException("Antes de registrar cambios escoja el XI inicial de " + c.nombreDe(x.getIdEquipo()) + ".");
            }
            Set<Integer> cancha = enCancha.get(x.getIdEquipo());
            if (salieron.contains(x.getIdSale())) {
                throw new ReglaNegocioException("#" + x.getDorsalSale() + " " + x.getNombreSale() + " ya había salido antes del minuto " + x.getMinuto() + ".");
            }
            if (!cancha.contains(x.getIdSale())) {
                throw new ReglaNegocioException("#" + x.getDorsalSale() + " " + x.getNombreSale() + " no está en la cancha en el minuto "
                        + x.getMinuto() + ": solo puede salir un titular o alguien que ya entró.");
            }
            if (xi.get(x.getIdEquipo()).contains(x.getIdEntra())) {
                throw new ReglaNegocioException("#" + x.getDorsalEntra() + " " + x.getNombreEntra() + " es titular: solo pueden entrar suplentes.");
            }
            if (salieron.contains(x.getIdEntra()) || entraron.contains(x.getIdEntra())) {
                throw new ReglaNegocioException("#" + x.getDorsalEntra() + " " + x.getNombreEntra()
                        + (salieron.contains(x.getIdEntra()) ? " ya fue sustituido y no puede volver a entrar." : " ya había entrado en otro cambio."));
            }
            salieron.add(x.getIdSale());
            entraron.add(x.getIdEntra());
            cancha.remove(x.getIdSale());
            cancha.add(x.getIdEntra());
        }
    }

    /**
     * Checks that the scorer belongs to the team credited with the goal (or the opponent for an own goal) and that
     * the optional assist comes from a different teammate.
     */
    private static void goles(Campeonato c, Partido partido, Partido datos, Map<Integer, Set<Integer>> validos) {
        for (Gol g : datos.getGoles()) {
            if (!partido.involucra(g.getIdEquipo())) {
                throw new ReglaNegocioException("Uno de los goles es de un equipo que no juega este partido.");
            }
            minuto(g.getMinuto(), 0, "del gol");
            int equipoAutor = g.isEnContra() ? partido.getRival(g.getIdEquipo()) : g.getIdEquipo();
            if (!juega(validos, equipoAutor, g.getIdAutor())) {
                throw new ReglaNegocioException("Uno de los goles es de un jugador que no está en la plantilla"
                        + (g.isEnContra() ? " del rival." : " de su equipo."));
            }
            if (g.tieneAsistencia()) {
                if (g.isEnContra()) {
                    throw new ReglaNegocioException("Un gol en contra no tiene asistencia.");
                }
                if (!juega(validos, g.getIdEquipo(), g.getIdAsistente())) {
                    throw new ReglaNegocioException("La asistencia del gol de " + g.getNombreAutor() + " es de un jugador que no está en su equipo.");
                }
                if (g.getIdAsistente() == g.getIdAutor()) {
                    throw new ReglaNegocioException(g.getNombreAutor() + " no puede darse la asistencia a sí mismo.");
                }
            }
        }
    }

    /** Checks that there are never more recorded goals than goals in the score, also when the score is lowered. */
    private static void cantidadDeGoles(Campeonato c, Partido partido, Partido datos) {
        for (int idEquipo : new int[]{partido.getIdLocal(), partido.getIdVisitante()}) {
            long registrados = datos.getGoles().stream().filter(g -> g.getIdEquipo() == idEquipo).count();
            int marcador = idEquipo == partido.getIdLocal() ? datos.getGolesLocal() : datos.getGolesVisitante();
            if (registrados > marcador) {
                throw new ReglaNegocioException("Hay " + registrados + (registrados == 1 ? " gol registrado" : " goles registrados")
                        + " de " + c.nombreDe(idEquipo) + ", pero el marcador dice " + marcador
                        + ". Corrija el marcador o quite goles en el editor del partido.");
            }
        }
    }

    /**
     * Finds a player of the championship in any team.
     *
     * @param c         championship
     * @param idJugador player identifier
     * @return the player, or {@code null} if no squad has it anymore
     */
    public static Jugador buscarJugador(Campeonato c, int idJugador) {
        for (Equipo e : c.getEquipos()) {
            for (Jugador j : e.getJugadores()) {
                if (j.getId() == idJugador) {
                    return j;
                }
            }
        }
        return null;
    }
}
