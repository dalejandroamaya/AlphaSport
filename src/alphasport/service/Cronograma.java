package alphasport.service;

import alphasport.model.Campeonato;
import alphasport.model.EstadoPartido;
import alphasport.model.Partido;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Automatic scheduling: the organizer gives the start date, the match days, the times and optionally the pitches,
 * and the pending matches are distributed. Each matchday starts on a new match day, no team plays twice on the
 * same day and each day fits as many matches as times multiplied by pitches; without pitches, each match goes to
 * the home team's stadium. It also checks dates typed by hand on a match.
 */
public final class Cronograma {

    private static final DateTimeFormatter DMA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private Cronograma() {
    }

    /**
     * Scheduling options given by the organizer.
     *
     * @param inicio first date to use
     * @param dias   days of the week with matches
     * @param horas  kick-off times as {@code HH:mm}
     * @param sedes  pitches to use, or empty to use each home stadium
     * @param todos  whether to reschedule pending matches that already have a date
     */
    public record Pedido(LocalDate inicio, Set<DayOfWeek> dias, List<String> horas, List<String> sedes, boolean todos) {
    }

    /**
     * Distributes the pending matches over the match days.
     *
     * @param c   championship
     * @param p   scheduling options
     * @param hoy today's date; the start cannot be earlier than the championship's creation (or today if unknown)
     * @return how many matches were scheduled and between which dates
     * @throws ReglaNegocioException if the start date, days or times are missing or invalid, or there is nothing
     *                               to schedule
     */
    public static String programar(Campeonato c, Pedido p, LocalDate hoy) {
        LocalDate minimo = minimoPermitido(c, hoy);
        if (p.inicio() == null) {
            throw new ReglaNegocioException("Escoja la fecha de inicio.");
        }
        if (p.inicio().isBefore(minimo)) {
            throw new ReglaNegocioException("La fecha de inicio no puede ser anterior al " + minimo.format(DMA) + ".");
        }
        if (p.dias() == null || p.dias().isEmpty()) {
            throw new ReglaNegocioException("Marque al menos un día de juego.");
        }
        List<String> horas = new ArrayList<>();
        for (String h : p.horas() == null ? List.<String>of() : p.horas()) {
            String limpia = h == null ? "" : h.trim();
            if (!limpia.matches("([01]\\d|2[0-3]):[0-5]\\d")) {
                throw new ReglaNegocioException("La hora «" + limpia + "» no es válida: escríbala como 15:00.");
            }
            if (!horas.contains(limpia)) {
                horas.add(limpia);
            }
        }
        if (horas.isEmpty()) {
            throw new ReglaNegocioException("Escriba al menos una hora de juego, por ejemplo 15:00.");
        }
        horas.sort(Comparator.naturalOrder());
        List<String> sedes = new ArrayList<>();
        for (String s : p.sedes() == null ? List.<String>of() : p.sedes()) {
            if (s != null && !s.isBlank() && !sedes.contains(s.trim())) {
                sedes.add(s.trim());
            }
        }
        // Matchdays (step + round) in order, with pending matches only: undated ones, or all when requested.
        Map<String, List<Partido>> jornadas = new LinkedHashMap<>();
        c.getPartidos().stream()
                .filter(x -> x.getEstado() == EstadoPartido.PENDIENTE && !x.isJugado())
                .filter(x -> p.todos() || fecha(x.getFecha()) == null)
                .sorted(Comparator.comparingInt(Partido::getPaso).thenComparingInt(Partido::getRonda).thenComparingInt(Partido::getId))
                .forEach(x -> jornadas.computeIfAbsent(x.getPaso() + "-" + x.getRonda(), k -> new ArrayList<>()).add(x));
        if (jornadas.isEmpty()) {
            throw new ReglaNegocioException(p.todos() ? "No hay partidos pendientes para programar."
                    : "Todos los partidos pendientes ya tienen fecha. Marque «Reprogramar también los que ya tienen fecha» para cambiarlas.");
        }
        int cupoPorDia = sedes.isEmpty() ? Integer.MAX_VALUE : horas.size() * sedes.size();
        LocalDate dia = siguienteDiaDeJuego(p.inicio(), p.dias());
        LocalDate primero = null, ultimo = null;
        int programados = 0;
        for (List<Partido> jornada : jornadas.values()) {
            List<Partido> faltan = new ArrayList<>(jornada);
            while (!faltan.isEmpty()) {
                Set<Integer> juegan = new HashSet<>();
                // With pitches: matches already at each time. Without pitches: one match per stadium and time.
                Map<String, Integer> usoHora = new HashMap<>();
                Map<String, Set<String>> estadiosPorHora = new HashMap<>();
                int enElDia = 0;
                List<Partido> siguenFaltando = new ArrayList<>();
                for (Partido x : faltan) {
                    if (enElDia >= cupoPorDia || juegan.contains(x.getIdLocal()) || juegan.contains(x.getIdVisitante())) {
                        siguenFaltando.add(x);
                        continue;
                    }
                    String sedeLocal = estadioDe(c, x);
                    String hora = null, sede = null;
                    for (String h : horas) {
                        if (sedes.isEmpty()) {
                            if (!estadiosPorHora.computeIfAbsent(h, k -> new HashSet<>()).contains(sedeLocal)) {
                                hora = h;
                                sede = sedeLocal;
                                break;
                            }
                        } else if (usoHora.getOrDefault(h, 0) < sedes.size()) {
                            hora = h;
                            sede = sedes.get(usoHora.getOrDefault(h, 0));
                            break;
                        }
                    }
                    if (hora == null) {
                        siguenFaltando.add(x);
                        continue;
                    }
                    usoHora.merge(hora, 1, Integer::sum);
                    estadiosPorHora.computeIfAbsent(hora, k -> new HashSet<>()).add(sede);
                    x.setFecha(dia.toString());
                    x.setHora(hora);
                    x.setSede(sede);
                    juegan.add(x.getIdLocal());
                    juegan.add(x.getIdVisitante());
                    enElDia++;
                    programados++;
                    primero = primero == null ? dia : primero;
                    ultimo = dia;
                }
                faltan = siguenFaltando;
                // What did not fit, and the next matchday, go to another day.
                dia = siguienteDiaDeJuego(dia.plusDays(1), p.dias());
            }
        }
        return "Se programaron " + programados + (programados == 1 ? " partido" : " partidos") + " del " + primero.format(DMA)
                + " al " + ultimo.format(DMA) + ". Puede ajustar cualquiera en su «Previa».";
    }

    private static String estadioDe(Campeonato c, Partido x) {
        var e = c.buscarEquipo(x.getIdLocal());
        return e == null || e.getEstadio() == null || e.getEstadio().isBlank() ? "Por definir" : e.getEstadio().trim();
    }

    private static LocalDate siguienteDiaDeJuego(LocalDate desde, Set<DayOfWeek> dias) {
        LocalDate d = desde;
        while (!dias.contains(d.getDayOfWeek())) {
            d = d.plusDays(1);
        }
        return d;
    }

    /**
     * Returns the earliest allowed match date: the day the championship was created, or today if unknown.
     *
     * @param c   championship
     * @param hoy today's date
     * @return the earliest allowed date
     */
    public static LocalDate minimoPermitido(Campeonato c, LocalDate hoy) {
        LocalDate creado = fecha(c.getFechaCreacion());
        return creado != null ? creado : hoy;
    }

    /**
     * Checks a date typed on a match: not before the championship existed and, for a played or live match, not
     * in the future. A match without date is accepted.
     *
     * @param c     championship
     * @param datos edited match
     * @param hoy   today's date
     * @throws ReglaNegocioException if the date breaks one of these rules
     */
    public static void validarFecha(Campeonato c, Partido datos, LocalDate hoy) {
        LocalDate f = fecha(datos.getFecha());
        if (f == null) {
            return;
        }
        LocalDate creado = fecha(c.getFechaCreacion());
        if (creado != null && f.isBefore(creado)) {
            throw new ReglaNegocioException("La fecha del partido no puede ser anterior al " + creado.format(DMA)
                    + ", el día en que se creó el campeonato.");
        }
        if ((datos.isJugado() || datos.getEstado() == EstadoPartido.EN_JUEGO) && f.isAfter(hoy)) {
            throw new ReglaNegocioException("Un partido jugado no puede tener una fecha futura (" + f.format(DMA)
                    + "). Corrija la fecha o déjelo pendiente.");
        }
    }

    /**
     * Parses an ISO date.
     *
     * @param texto date text
     * @return the date, or {@code null} if it is empty or not a date (for example {@code Por definir})
     */
    static LocalDate fecha(String texto) {
        try {
            return texto == null || texto.isBlank() ? null : LocalDate.parse(texto.trim());
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
    }
}
