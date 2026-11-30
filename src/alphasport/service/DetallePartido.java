package alphasport.service;

import alphasport.model.Campeonato;
import alphasport.model.DirectorTecnico;
import alphasport.model.Equipo;
import alphasport.model.Formacion;
import alphasport.model.Jugador;
import alphasport.model.Partido;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Detail of a match: head to head, recent form of each team and the line-ups on the pitch according to the chosen
 * {@link Formacion}. Teams are matched by name so the active championship can be crossed with the history, where
 * ids may differ. Only matches played before the requested one count.
 */
public class DetallePartido {

    /** Matches shown in the head to head. */
    public static final int MAXIMO_CARA_A_CARA = 10;
    /** Matches shown in each team's recent form. */
    public static final int MAXIMO_RACHA = 5;

    /**
     * A played match described without ids, valid for the active championship and the history.
     *
     * @param competicion    championship name
     * @param ronda          round or phase name
     * @param fecha          match date
     * @param local          home team name
     * @param visitante      away team name
     * @param golesLocal     home goals
     * @param golesVisitante away goals
     * @param ganador        winner name, or {@code null} for a draw
     */
    public record Registro(String competicion, String ronda, String fecha, String local, String visitante,
            int golesLocal, int golesVisitante, String ganador) {

        /**
         * Tells whether the team played this match.
         *
         * @param equipo team name
         * @return {@code true} if it was home or away
         */
        public boolean juega(String equipo) {
            return mismo(local, equipo) || mismo(visitante, equipo);
        }

        /**
         * Returns the result from the team's point of view.
         *
         * @param equipo team name
         * @return {@code V} for a win, {@code E} for a draw or {@code D} for a loss
         */
        public char resultadoPara(String equipo) {
            if (ganador == null) {
                return 'E';
            }
            return mismo(ganador, equipo) ? 'V' : 'D';
        }

        /**
         * Formats the score.
         *
         * @return the score as {@code home - away}
         */
        public String marcador() {
            return golesLocal + " - " + golesVisitante;
        }
    }

    /**
     * Head-to-head summary.
     *
     * @param victoriasLocal     wins of the home team
     * @param empates            draws
     * @param victoriasVisitante wins of the away team
     */
    public record ResumenCaraACara(int victoriasLocal, int empates, int victoriasVisitante) {
    }

    /**
     * A slot on the pitch.
     *
     * @param linea   line: 0 goalkeeper, then defence, midfield and attack
     * @param orden   position within the line, left to right
     * @param jugador player in the slot, or {@code null} if not confirmed
     */
    public record Puesto(int linea, int orden, Jugador jugador) {
    }

    /**
     * Line-up of one team.
     *
     * @param formacion        formation text
     * @param formacionElegida whether the formation was chosen or is the default
     * @param confirmada       whether a starting eleven was recorded
     * @param lineas           slots of each line, goalkeeper first
     * @param suplentes        substitutes, ordered by line
     * @param directorTecnico  coach, or {@code null}
     */
    public record Alineacion(String formacion, boolean formacionElegida, boolean confirmada, List<List<Puesto>> lineas,
            List<Jugador> suplentes, DirectorTecnico directorTecnico) {
    }

    private final Partido partido;
    private final String local;
    private final String visitante;
    private final List<Registro> caraACara;
    private final List<Registro> rachaLocal;
    private final List<Registro> rachaVisitante;
    private final Alineacion alineacionLocal;
    private final Alineacion alineacionVisitante;

    /**
     * Builds the detail of a match.
     *
     * @param actual    active championship
     * @param historial archived championships
     * @param partido   match to describe
     */
    public DetallePartido(Campeonato actual, List<Campeonato> historial, Partido partido) {
        this.partido = partido;
        this.local = actual.nombreDe(partido.getIdLocal());
        this.visitante = actual.nombreDe(partido.getIdVisitante());
        List<Registro> previos = partidosPrevios(actual, historial, partido);
        this.caraACara = previos.stream().filter(r -> r.juega(local) && r.juega(visitante))
                .limit(MAXIMO_CARA_A_CARA).toList();
        this.rachaLocal = previos.stream().filter(r -> r.juega(local)).limit(MAXIMO_RACHA).toList();
        this.rachaVisitante = previos.stream().filter(r -> r.juega(visitante)).limit(MAXIMO_RACHA).toList();
        this.alineacionLocal = alineacion(actual.buscarEquipo(partido.getIdLocal()), partido.getFormacionLocal(),
                partido.getTitularesLocal());
        this.alineacionVisitante = alineacion(actual.buscarEquipo(partido.getIdVisitante()), partido.getFormacionVisitante(),
                partido.getTitularesVisitante());
    }

    private static List<Registro> partidosPrevios(Campeonato actual, List<Campeonato> historial, Partido partido) {
        List<Registro> lista = new ArrayList<>();
        List<Partido> delActual = actual.getPartidos();
        int posicion = delActual.indexOf(partido);
        for (int i = posicion - 1; i >= 0; i--) {
            agregarSiJugado(lista, actual, delActual.get(i));
        }
        List<Campeonato> anteriores = new ArrayList<>(historial);
        anteriores.removeIf(h -> h.getCodigo() != null && h.getCodigo().equals(actual.getCodigo()));
        anteriores.sort(Comparator.comparing((Campeonato h) -> h.getFechaArchivo() == null ? "" : h.getFechaArchivo()).reversed());
        for (Campeonato h : anteriores) {
            List<Partido> partidos = h.getPartidos();
            for (int i = partidos.size() - 1; i >= 0; i--) {
                agregarSiJugado(lista, h, partidos.get(i));
            }
        }
        return lista;
    }

    private static void agregarSiJugado(List<Registro> lista, Campeonato c, Partido p) {
        if (!p.isJugado()) {
            return;
        }
        int ganador = p.getGanador();
        String ronda = !p.getNombreRonda().isBlank() ? p.getNombreRonda()
                : p.getIndiceFase() < c.getFases().size() ? c.getFases().get(p.getIndiceFase()).getNombre() : "";
        lista.add(new Registro(c.getNombreCampeonato(), ronda, p.getFecha(), c.nombreDe(p.getIdLocal()),
                c.nombreDe(p.getIdVisitante()), p.getGolesLocal(), p.getGolesVisitante(),
                ganador < 0 ? null : c.nombreDe(ganador)));
    }

    /**
     * Places the starting eleven on the pitch according to the formation, from left to right on each line.
     *
     * @param equipo         team, or {@code null}
     * @param textoFormacion chosen formation, or blank for the default
     * @param titulares      starters in selection order
     * @return the line-up
     */
    static Alineacion alineacion(Equipo equipo, String textoFormacion, List<Integer> titulares) {
        Formacion elegida = Formacion.desdeTexto(textoFormacion);
        Formacion formacion = elegida != null ? elegida : Formacion.POR_DEFECTO;
        List<Jugador> xi = new ArrayList<>();
        if (equipo != null) {
            for (int id : titulares) {
                equipo.getJugadores().stream().filter(j -> j.getId() == id).findFirst().ifPresent(xi::add);
            }
        }
        boolean confirmada = !xi.isEmpty();
        // Goalkeeper: the first one marked as such, or the first in the list if nobody is.
        Jugador portero = xi.stream().filter(j -> grupo(j) == 0).findFirst().orElse(xi.isEmpty() ? null : xi.get(0));
        List<Jugador> campo = new ArrayList<>(xi);
        campo.remove(portero);
        campo.sort(Comparator.comparingInt(DetallePartido::grupo).thenComparingInt(DetallePartido::lado));

        List<List<Puesto>> lineas = new ArrayList<>();
        lineas.add(List.of(new Puesto(0, 0, portero)));
        int siguiente = 0;
        int[] cantidades = formacion.getLineas();
        for (int l = 0; l < cantidades.length; l++) {
            List<Jugador> deLinea = new ArrayList<>();
            for (int k = 0; k < cantidades[l]; k++) {
                deLinea.add(siguiente < campo.size() ? campo.get(siguiente++) : null);
            }
            // Within a line: left, centre, right; empty slots go last.
            deLinea.sort(Comparator.comparingInt((Jugador j) -> j == null ? 9 : lado(j)));
            List<Puesto> puestos = new ArrayList<>();
            for (int k = 0; k < deLinea.size(); k++) {
                puestos.add(new Puesto(l + 1, k, deLinea.get(k)));
            }
            lineas.add(puestos);
        }
        List<Jugador> suplentes = !confirmada ? List.of() : equipo.getJugadores().stream().filter(j -> !xi.contains(j))
                .sorted(Jugador.POR_LINEA).toList();
        return new Alineacion(formacion.getTexto(), elegida != null, confirmada, lineas, suplentes,
                equipo == null ? null : equipo.getDirectorTecnico());
    }

    /**
     * Returns the player's line as in {@link Jugador#getLinea}; an unknown position goes to midfield.
     *
     * @param j player
     * @return 0 goalkeeper, 1 defence, 2 midfield or 3 attack
     */
    static int grupo(Jugador j) {
        int linea = j.getLinea();
        return linea == Jugador.SIN_LINEA ? 2 : linea;
    }

    /**
     * Returns the side of the pitch from the position name.
     *
     * @param j player
     * @return 0 left, 1 centre or 2 right
     */
    static int lado(Jugador j) {
        String posicion = j.getPosicion() == null ? "" : j.getPosicion().toLowerCase(Locale.ROOT);
        return posicion.contains("izquierd") ? 0 : posicion.contains("derech") ? 2 : 1;
    }

    private static boolean mismo(String a, String b) {
        return a != null && b != null && a.trim().equalsIgnoreCase(b.trim());
    }


    public Partido getPartido() {
        return partido;
    }

    public String getLocal() {
        return local;
    }

    public String getVisitante() {
        return visitante;
    }

    public List<Registro> getCaraACara() {
        return caraACara;
    }

    /**
     * Counts wins and draws in the head to head, from the home team's point of view.
     *
     * @return the head-to-head summary
     */
    public ResumenCaraACara getResumenCaraACara() {
        int vl = 0, e = 0, vv = 0;
        for (Registro r : caraACara) {
            char x = r.resultadoPara(local);
            if (x == 'V') {
                vl++;
            } else if (x == 'D') {
                vv++;
            } else {
                e++;
            }
        }
        return new ResumenCaraACara(vl, e, vv);
    }

    public List<Registro> getRachaLocal() {
        return rachaLocal;
    }

    public List<Registro> getRachaVisitante() {
        return rachaVisitante;
    }

    public Alineacion getAlineacionLocal() {
        return alineacionLocal;
    }

    public Alineacion getAlineacionVisitante() {
        return alineacionVisitante;
    }
}
