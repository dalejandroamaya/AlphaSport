package alphasport.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import alphasport.service.formatos.FormatoCampeonato;
import alphasport.model.Campeonato;
import alphasport.model.ConfiguracionTorneo;
import alphasport.model.Equipo;
import alphasport.model.EstadoPartido;
import alphasport.model.Fase;
import alphasport.model.Partido;
import alphasport.model.TipoFase;

/**
 * Championship engine: creates the phases, generates the rounds, decides who advances and controls match
 * editing. The {@link FormatoCampeonato} decides which phases a tournament has; the engine knows how each phase
 * type is played (league, groups, Swiss, knockout and double elimination), using {@link TablaPosiciones} and
 * {@link GeneradorFixture}.
 */
public class MotorCampeonato {

    /** Bracket name of the winners side in double elimination. */
    public static final String LLAVE_GANADORES = "Ganadores";
    /** Bracket name of the losers side in double elimination. */
    public static final String LLAVE_PERDEDORES = "Perdedores";
    /** Bracket name of the grand final in double elimination. */
    public static final String LLAVE_GRAN_FINAL = "Gran final";

    private final Campeonato campeonato;
    private final TablaPosiciones tabla;
    private final FormatoCampeonato formato;

    /**
     * Creates the engine for a championship and its format.
     *
     * @param campeonato championship to drive
     */
    public MotorCampeonato(Campeonato campeonato) {
        this.campeonato = campeonato;
        this.tabla = new TablaPosiciones(campeonato);
        this.formato = FormatoCampeonato.crear(campeonato.getFormato());
    }

    /**
     * Returns the championship driven by this engine.
     *
     * @return the championship
     */
    public Campeonato getCampeonato() {
        return campeonato;
    }

    /**
     * Returns the champion of each division of a league with divisions: the leader of each table, where index 0
     * (Liga A) is also the tournament champion.
     *
     * @return the champions by division, or an empty list if the tournament has not finished or has no divisions
     */
    public ArrayList<Integer> campeonesPorDivision() {
        ArrayList<Integer> campeones = new ArrayList<>();
        if (!campeonato.isTerminado() || campeonato.getFases().isEmpty() || !campeonato.getFases().get(0).isDivisiones()) {
            return campeones;
        }
        for (int g = 0; g < campeonato.getFases().get(0).getGrupos().size(); g++) {
            ArrayList<FilaTabla> tabla = tablaDeGrupo(0, g);
            campeones.add(tabla.isEmpty() ? -1 : tabla.get(0).getIdEquipo());
        }
        return campeones;
    }

    /**
     * Describes the champion, or the champion of each division.
     *
     * @return {@code Campeón: X}, or {@code Campeones: Liga A: X · Liga B: Y · ...} with divisions
     */
    public String textoCampeones() {
        ArrayList<Integer> porDivision = campeonesPorDivision();
        if (porDivision.isEmpty()) {
            return "Campeón: " + campeonato.nombreDe(campeonato.getIdCampeon());
        }
        ArrayList<String> partes = new ArrayList<>();
        for (int d = 0; d < porDivision.size(); d++) {
            partes.add(campeonato.getFases().get(0).nombreGrupo(d) + ": " + campeonato.nombreDe(porDivision.get(d)));
        }
        return "Campeones: " + String.join(" · ", partes);
    }

    /**
     * Tells whether the format can have brackets; otherwise the screens hide the brackets section.
     *
     * @return {@code true} if brackets may exist
     */
    public boolean usaLlaves() {
        return formato.usaLlaves();
    }

    /**
     * Returns the standings calculator of the championship.
     *
     * @return the standings calculator
     */
    public TablaPosiciones getTabla() {
        return tabla;
    }

    /**
     * Returns the tournament rules.
     *
     * @return the configuration
     */
    public ConfiguracionTorneo getConfiguracion() {
        return campeonato.getConfiguracion();
    }

    /**
     * Generates the first phase with its automatic fixture.
     *
     * @return the message for the user
     * @throws IllegalStateException with a message for the user if it already started, has fewer than two teams
     *                               or the format rejects the configuration
     */
    public String iniciar() {
        if (campeonato.isIniciado()) {
            throw new IllegalStateException("El campeonato ya fue iniciado.");
        }
        if (campeonato.getEquiposActivos().size() < 2) {
            throw new IllegalStateException("Debe registrar al menos 2 equipos.");
        }
        String error = formato.validar(campeonato);
        if (error != null) {
            throw new IllegalStateException(error);
        }
        Fase primera = formato.crearPrimeraFase(campeonato, this);
        agregarFase(primera);
        return "Campeonato iniciado. Se genero: " + primera.getNombre() + ".";
    }

    /**
     * Moves to the next round or phase once the current one is complete, or declares the champion when no phase
     * is left.
     *
     * @return the message for the user
     * @throws IllegalStateException with a message for the user if the championship cannot advance yet
     */
    public String avanzar() {
        if (!campeonato.isIniciado()) {
            return iniciar();
        }
        if (campeonato.isTerminado()) {
            throw new IllegalStateException("El campeonato ya termino. Campeon: "
                    + campeonato.nombreDe(campeonato.getIdCampeon()));
        }
        int indice = campeonato.getFases().size() - 1;
        Fase fase = campeonato.getFases().get(indice);

        int pendientes = contarPendientes(indice);
        if (pendientes > 0) {
            throw new IllegalStateException((pendientes == 1 ? "Falta 1 partido" : "Faltan " + pendientes + " partidos")
                    + " por jugar en la fase actual.\n"
                    + "Los aplazados o suspendidos deben reprogramarse y jugarse (o darse por W.O.).");
        }
        String error = validarRondaDefinida(fase, indice);
        if (error != null) {
            throw new IllegalStateException(error);
        }

        if (generarSiguienteRonda(fase, indice)) {
            return "Se genero la siguiente ronda de " + fase.getNombre() + ".";
        }

        Fase siguiente = formato.crearSiguienteFase(campeonato, this, indice);
        if (siguiente == null) {
            int ganador = ganadorDeFase(indice);
            if (ganador == -1) {
                throw new IllegalStateException("No se pudo determinar el campeon.");
            }
            campeonato.setIdCampeon(ganador);
            return "¡El campeonato termino! " + textoCampeones();
        }
        agregarFase(siguiente);
        return "Comienza la fase: " + siguiente.getNombre() + ".";
    }

    /**
     * Counts the unplayed matches of a phase.
     *
     * @param indiceFase phase index
     * @return the pending matches
     */
    public int contarPendientes(int indiceFase) {
        int pendientes = 0;
        for (Partido p : campeonato.partidosDeFase(indiceFase)) {
            if (!p.isJugado()) {
                pendientes++;
            }
        }
        return pendientes;
    }

    /**
     * Describes where the championship stands: not started, the current phase and round with its pending
     * matches, or finished with its champion. The text matches the web version ({@code motor.js}).
     *
     * @return the state text
     */
    public String describirEstado() {
        if (!campeonato.isIniciado()) {
            return "Sin iniciar: registre los equipos y pulse «Iniciar campeonato».";
        }
        if (campeonato.isTerminado()) {
            return "Terminado. " + textoCampeones();
        }
        int indice = campeonato.getFases().size() - 1;
        Fase fase = campeonato.getFaseActual();
        int pendientes = contarPendientes(indice);
        String texto = "Fase actual: " + fase.getNombre();
        if (fase.getTipo() != TipoFase.LIGA && fase.getTipo() != TipoFase.GRUPOS) {
            texto += " · ronda " + ultimaRonda(indice);
        }
        return texto + (pendientes > 0 ? " · " + (pendientes == 1 ? "1 partido pendiente" : pendientes + " partidos pendientes")
                : " · completa: pulse «Cerrar ronda y avanzar»");
    }

    private void agregarFase(Fase fase) {
        campeonato.setPasoActual(campeonato.getPasoActual() + 1);
        fase.setPasoInicio(campeonato.getPasoActual());
        campeonato.getFases().add(fase);
        int indice = campeonato.getFases().size() - 1;
        switch (fase.getTipo()) {
            case LIGA:
                generarTodosContraTodos(indice, fase.getParticipantes(), "", fase.isIdaYVuelta());
                break;
            case GRUPOS:
                for (int g = 0; g < fase.getGrupos().size(); g++) {
                    generarTodosContraTodos(indice, fase.getGrupos().get(g), Fase.letraGrupo(g), fase.isIdaYVuelta());
                }
                break;
            case SUIZO:
                generarRondaSuiza(fase, indice, 1);
                break;
            case ELIMINATORIA:
                generarRondaEliminatoria(fase, indice, 1);
                break;
            case DOBLE_ELIMINACION:
                generarRondaDoble(fase, indice, 1);
                break;
        }
    }

    private boolean generarSiguienteRonda(Fase fase, int indice) {
        int ronda = ultimaRonda(indice);
        switch (fase.getTipo()) {
            case SUIZO:
                if (ronda < fase.getRondasSuizo()) {
                    campeonato.setPasoActual(campeonato.getPasoActual() + 1);
                    generarRondaSuiza(fase, indice, ronda + 1);
                    return true;
                }
                return false;
            case ELIMINATORIA:
                if (fase.getMaxRondas() > 0 && ronda >= fase.getMaxRondas()) {
                    return false;
                }
                if (ganadoresDeRonda(fase, indice, ronda).size() < 2) {
                    return false;
                }
                campeonato.setPasoActual(campeonato.getPasoActual() + 1);
                generarRondaEliminatoria(fase, indice, ronda + 1);
                return true;
            case DOBLE_ELIMINACION:
                if (campeonDoble(fase, indice) != -1) {
                    return false;
                }
                campeonato.setPasoActual(campeonato.getPasoActual() + 1);
                generarRondaDoble(fase, indice, ronda + 1);
                return true;
            default:
                return false;
        }
    }

    /**
     * Returns the highest round generated in a phase.
     *
     * @param indiceFase phase index
     * @return the last round number, or {@code 0} without matches
     */
    public int ultimaRonda(int indiceFase) {
        int ronda = 0;
        for (Partido p : campeonato.partidosDeFase(indiceFase)) {
            ronda = Math.max(ronda, p.getRonda());
        }
        return ronda;
    }

    private String validarRondaDefinida(Fase fase, int indice) {
        int ronda = ultimaRonda(indice);
        for (Partido p : campeonato.partidosDeFase(indice)) {
            if (p.getRonda() != ronda || !p.isEliminatorio()) {
                continue;
            }
            boolean sinGanador;
            if (fase.getTipo() == TipoFase.ELIMINATORIA) {
                sinGanador = ganadorSerie(fase, indice, p.getSerie(), esFinal(fase, indice, ronda)) == -1;
            } else {
                sinGanador = p.getGanador() == -1;
            }
            if (sinGanador) {
                return "La llave " + campeonato.nombreDe(p.getIdLocal()) + " vs "
                        + campeonato.nombreDe(p.getIdVisitante()) + " termino empatada.\n"
                        + "Edite el partido y registre la definicion por penales.";
            }
        }
        return null;
    }

    private Partido nuevoPartido(int indiceFase, int local, int visitante, int ronda, String nombreRonda) {
        Partido p = campeonato.crearPartido(local, visitante);
        p.setIndiceFase(indiceFase);
        p.setPaso(campeonato.getPasoActual());
        p.setRonda(ronda);
        p.setNombreRonda(nombreRonda);
        Equipo equipoLocal = campeonato.buscarEquipo(local);
        if (equipoLocal != null && equipoLocal.getEstadio() != null) {
            p.setSede(equipoLocal.getEstadio());
        }
        return p;
    }

    /**
     * Orders the teams for the draw, randomly with the championship seed or by registration order, so the first
     * registered team is the top seed. Used by the formats when they create phases.
     *
     * @param equipos teams to seed
     * @return the team ids, best seed first
     */
    public ArrayList<Integer> sembrar(List<Equipo> equipos) {
        ArrayList<Equipo> lista = new ArrayList<>(equipos);
        if (getConfiguracion().isSorteoAleatorio()) {
            Collections.shuffle(lista, new Random(campeonato.getSemilla()));
        }
        ArrayList<Integer> ids = new ArrayList<>();
        for (Equipo e : lista) {
            ids.add(e.getId());
        }
        return ids;
    }

    /**
     * Creates a league phase.
     *
     * @param nombre     phase name
     * @param ids        participating teams
     * @param idaYVuelta whether each pair plays home and away
     * @return the phase, not yet added to the championship
     */
    public Fase crearFaseLiga(String nombre, List<Integer> ids, boolean idaYVuelta) {
        Fase fase = new Fase(nombre, TipoFase.LIGA);
        fase.setParticipantes(new ArrayList<>(ids));
        fase.setIdaYVuelta(idaYVuelta);
        return fase;
    }

    /**
     * Creates a group phase.
     *
     * @param nombre     phase name
     * @param grupos     teams of each group
     * @param idaYVuelta whether each pair plays home and away
     * @return the phase, not yet added to the championship
     */
    public Fase crearFaseGrupos(String nombre, ArrayList<ArrayList<Integer>> grupos, boolean idaYVuelta) {
        Fase fase = new Fase(nombre, TipoFase.GRUPOS);
        fase.setGrupos(grupos);
        for (ArrayList<Integer> grupo : grupos) {
            fase.getParticipantes().addAll(grupo);
        }
        fase.setIdaYVuelta(idaYVuelta);
        return fase;
    }

    /**
     * Draws the groups by pots, as in the World Cup: pot 1 holds the best seeds, pot 2 the next ones, and each
     * group receives one team from each pot.
     *
     * @param sembrados      team ids, best seed first
     * @param cantidadGrupos number of groups
     * @return the teams of each group
     */
    public ArrayList<ArrayList<Integer>> repartirPorBombos(List<Integer> sembrados, int cantidadGrupos) {
        ArrayList<ArrayList<Integer>> grupos = new ArrayList<>();
        for (int g = 0; g < cantidadGrupos; g++) {
            grupos.add(new ArrayList<>());
        }
        Random azar = new Random(campeonato.getSemilla() + 17);
        for (int inicio = 0; inicio < sembrados.size(); inicio += cantidadGrupos) {
            ArrayList<Integer> bombo = new ArrayList<>(sembrados.subList(inicio, Math.min(inicio + cantidadGrupos, sembrados.size())));
            if (getConfiguracion().isSorteoAleatorio()) {
                Collections.shuffle(bombo, azar);
            }
            for (int i = 0; i < bombo.size(); i++) {
                grupos.get(i).add(bombo.get(i));
            }
        }
        return grupos;
    }

    /**
     * Splits the teams in a snake pattern: with 8 teams and 2 groups, A = 1, 4, 5, 8 and B = 2, 3, 6, 7.
     *
     * @param sembrados      team ids, best seed first
     * @param cantidadGrupos number of groups
     * @return the teams of each group
     */
    public ArrayList<ArrayList<Integer>> repartirEnSerpentina(List<Integer> sembrados, int cantidadGrupos) {
        ArrayList<ArrayList<Integer>> grupos = new ArrayList<>();
        for (int g = 0; g < cantidadGrupos; g++) {
            grupos.add(new ArrayList<>());
        }
        for (int i = 0; i < sembrados.size(); i++) {
            int vuelta = i / cantidadGrupos;
            int posicion = i % cantidadGrupos;
            int grupo = (vuelta % 2 == 0) ? posicion : cantidadGrupos - 1 - posicion;
            grupos.get(grupo).add(sembrados.get(i));
        }
        return grupos;
    }

    /**
     * Creates a knockout phase with its seeded bracket.
     *
     * @param nombre           phase name
     * @param sembrados        team ids, best seed first
     * @param idaYVuelta       whether ties are played over two legs
     * @param finalUnica       whether the final is a single match
     * @param ventajaDeportiva whether the better seed advances when a tie stays level without penalties, except
     *                         in the final
     * @param maxRondas        maximum rounds to play, or {@code 0} for all
     * @return the phase, not yet added to the championship
     */
    public Fase crearFaseEliminatoria(String nombre, List<Integer> sembrados, boolean idaYVuelta,
            boolean finalUnica, boolean ventajaDeportiva, int maxRondas) {
        Fase fase = new Fase(nombre, TipoFase.ELIMINATORIA);
        fase.setParticipantes(new ArrayList<>(sembrados));
        fase.setCuadro(GeneradorFixture.cuadroDesdeSiembra(sembrados));
        fase.setIdaYVuelta(idaYVuelta);
        fase.setFinalUnica(finalUnica);
        fase.setVentajaDeportiva(ventajaDeportiva);
        fase.setMaxRondas(maxRondas);
        return fase;
    }

    /**
     * Tries to keep two teams of the same group apart in the first round by swapping opponents between ties.
     *
     * @param fase    knockout phase whose bracket is adjusted
     * @param grupoDe team id to the group it came from
     */
    public void evitarCrucesMismoGrupo(Fase fase, HashMap<Integer, String> grupoDe) {
        ArrayList<Integer> cuadro = fase.getCuadro();
        for (int i = 0; i + 1 < cuadro.size(); i += 2) {
            int a = cuadro.get(i);
            int b = cuadro.get(i + 1);
            if (a == Fase.LIBRE || b == Fase.LIBRE || !grupoDe.get(a).equals(grupoDe.get(b))) {
                continue;
            }
            for (int j = 0; j + 1 < cuadro.size(); j += 2) {
                int c = cuadro.get(j);
                int d = cuadro.get(j + 1);
                if (j == i || c == Fase.LIBRE || d == Fase.LIBRE) {
                    continue;
                }
                if (!grupoDe.get(a).equals(grupoDe.get(d)) && !grupoDe.get(c).equals(grupoDe.get(b))) {
                    cuadro.set(i + 1, d);
                    cuadro.set(j + 1, b);
                    break;
                }
            }
        }
    }

    /**
     * Creates a Swiss-system phase.
     *
     * @param nombre    phase name
     * @param sembrados team ids, best seed first
     * @param rondas    rounds to play, limited to the number of teams minus one
     * @return the phase, not yet added to the championship
     */
    public Fase crearFaseSuiza(String nombre, List<Integer> sembrados, int rondas) {
        Fase fase = new Fase(nombre, TipoFase.SUIZO);
        fase.setParticipantes(new ArrayList<>(sembrados));
        fase.setRondasSuizo(Math.max(1, Math.min(rondas, sembrados.size() - 1)));
        return fase;
    }

    /**
     * Creates a double-elimination phase.
     *
     * @param nombre      phase name
     * @param sembrados   team ids, best seed first
     * @param conReinicio whether the grand final is replayed if the losers' side winner wins it
     * @return the phase, not yet added to the championship
     */
    public Fase crearFaseDobleEliminacion(String nombre, List<Integer> sembrados, boolean conReinicio) {
        Fase fase = new Fase(nombre, TipoFase.DOBLE_ELIMINACION);
        fase.setParticipantes(new ArrayList<>(sembrados));
        fase.setCuadro(GeneradorFixture.cuadroDesdeSiembra(sembrados));
        fase.setConReinicio(conReinicio);
        return fase;
    }

    /**
     * Computes the standings of a whole phase.
     *
     * @param indiceFase phase index
     * @return the sorted rows
     */
    public ArrayList<FilaTabla> tablaDeFase(int indiceFase) {
        Fase fase = campeonato.getFases().get(indiceFase);
        return tabla.calcular(campeonato.partidosDeFase(indiceFase), fase.getParticipantes());
    }

    /**
     * Computes the standings of one group of a phase.
     *
     * @param indiceFase  phase index
     * @param indiceGrupo group index, {@code 0} being group A
     * @return the sorted rows
     */
    public ArrayList<FilaTabla> tablaDeGrupo(int indiceFase, int indiceGrupo) {
        Fase fase = campeonato.getFases().get(indiceFase);
        String letra = Fase.letraGrupo(indiceGrupo);
        ArrayList<Partido> partidosGrupo = new ArrayList<>();
        for (Partido p : campeonato.partidosDeFase(indiceFase)) {
            if (letra.equals(p.getGrupo())) {
                partidosGrupo.add(p);
            }
        }
        ArrayList<FilaTabla> filas = tabla.calcular(partidosGrupo, fase.getGrupos().get(indiceGrupo));
        for (FilaTabla f : filas) {
            f.setGrupo(letra);
        }
        return filas;
    }

    /**
     * Extracts the team ids of some rows, keeping their order.
     *
     * @param filas standings rows
     * @return the team ids
     */
    public static ArrayList<Integer> ids(List<FilaTabla> filas) {
        ArrayList<Integer> ids = new ArrayList<>();
        for (FilaTabla f : filas) {
            ids.add(f.getIdEquipo());
        }
        return ids;
    }

    /**
     * Returns the winner of a phase according to its type.
     *
     * @param indiceFase phase index
     * @return the winning team id, or {@code -1} if it is not decided
     */
    public int ganadorDeFase(int indiceFase) {
        Fase fase = campeonato.getFases().get(indiceFase);
        switch (fase.getTipo()) {
            case LIGA:
            case SUIZO:
                return tablaDeFase(indiceFase).get(0).getIdEquipo();
            case GRUPOS:
                return tablaDeGrupo(indiceFase, 0).get(0).getIdEquipo();
            case ELIMINATORIA:
                return ganadorEliminatoria(fase, indiceFase);
            case DOBLE_ELIMINACION:
                return campeonDoble(fase, indiceFase);
            default:
                return -1;
        }
    }

    private void generarTodosContraTodos(int indiceFase, List<Integer> ids, String grupo, boolean idaYVuelta) {
        ArrayList<ArrayList<int[]>> jornadas = GeneradorFixture.todosContraTodos(ids, idaYVuelta);
        for (int j = 0; j < jornadas.size(); j++) {
            for (int[] cruce : jornadas.get(j)) {
                Partido p = nuevoPartido(indiceFase, cruce[0], cruce[1], j + 1, "Jornada " + (j + 1));
                p.setGrupo(grupo);
            }
        }
    }

    /**
     * Builds the key that identifies a knockout tie.
     *
     * @param indiceFase phase index
     * @param ronda      round number
     * @param numero     tie number within the round
     * @return the key, such as {@code F1-R2-S0}
     */
    public static String claveSerie(int indiceFase, int ronda, int numero) {
        return "F" + indiceFase + "-R" + ronda + "-S" + numero;
    }

    /**
     * Lists the teams playing a round in bracket order: positions 0 and 1 meet, 2 and 3 meet, and so on.
     *
     * @param fase       knockout phase
     * @param indiceFase phase index
     * @param ronda      round number
     * @return the team ids, with {@code -1} for undecided slots
     */
    public ArrayList<Integer> entrantesDeRonda(Fase fase, int indiceFase, int ronda) {
        if (ronda <= 1) {
            return new ArrayList<>(fase.getCuadro());
        }
        return ganadoresDeRonda(fase, indiceFase, ronda - 1);
    }

    /**
     * Lists the winner of each tie of a round.
     *
     * @param fase       knockout phase
     * @param indiceFase phase index
     * @param ronda      round number
     * @return the winners, with {@code -1} for ties not yet decided
     */
    public ArrayList<Integer> ganadoresDeRonda(Fase fase, int indiceFase, int ronda) {
        ArrayList<Integer> entrantes = entrantesDeRonda(fase, indiceFase, ronda);
        ArrayList<Integer> ganadores = new ArrayList<>();
        boolean esFinal = entrantes.size() == 2;
        for (int i = 0; i + 1 < entrantes.size(); i += 2) {
            int a = entrantes.get(i);
            int b = entrantes.get(i + 1);
            if (a == Fase.LIBRE) {
                ganadores.add(b);
            } else if (b == Fase.LIBRE) {
                ganadores.add(a);
            } else if (a == -1 || b == -1) {
                ganadores.add(-1);
            } else {
                ganadores.add(ganadorSerie(fase, indiceFase, claveSerie(indiceFase, ronda, i / 2), esFinal));
            }
        }
        return ganadores;
    }

    private boolean esFinal(Fase fase, int indiceFase, int ronda) {
        return entrantesDeRonda(fase, indiceFase, ronda).size() == 2;
    }

    /**
     * Returns the winner of a knockout phase, stopping at its maximum number of rounds.
     *
     * @param fase       knockout phase
     * @param indiceFase phase index
     * @return the winning team id, or {@code -1} if not decided
     */
    public int ganadorEliminatoria(Fase fase, int indiceFase) {
        ArrayList<Integer> entrantes = fase.getCuadro();
        int ronda = 1;
        while (entrantes.size() > 1) {
            entrantes = ganadoresDeRonda(fase, indiceFase, ronda);
            ronda++;
            if (fase.getMaxRondas() > 0 && ronda > fase.getMaxRondas()) {
                break;
            }
        }
        return entrantes.size() == 1 ? entrantes.get(0) : -1;
    }

    /**
     * Lists the matches of a tie, first leg first.
     *
     * @param clave tie key from {@link #claveSerie}
     * @return the matches of the tie
     */
    public ArrayList<Partido> partidosDeSerie(String clave) {
        ArrayList<Partido> serie = new ArrayList<>();
        for (Partido p : campeonato.getPartidos()) {
            if (clave.equals(p.getSerie())) {
                serie.add(p);
            }
        }
        serie.sort((a, b) -> Integer.compare(a.getPierna(), b.getPierna()));
        return serie;
    }

    /**
     * Decides a tie: aggregate score, then the penalties of the last match and, if the phase allows it and it is
     * not the final, the better seed.
     *
     * @param fase       knockout phase
     * @param indiceFase phase index
     * @param clave      tie key
     * @param esFinal    whether the tie is the final
     * @return the winning team id, or {@code -1} if a match is unplayed or the tie is still level
     */
    public int ganadorSerie(Fase fase, int indiceFase, String clave, boolean esFinal) {
        ArrayList<Partido> serie = partidosDeSerie(clave);
        if (serie.isEmpty()) {
            return -1;
        }
        for (Partido p : serie) {
            if (!p.isJugado()) {
                return -1;
            }
        }
        int a = serie.get(0).getIdLocal();
        int b = serie.get(0).getIdVisitante();
        int golesA = 0;
        int golesB = 0;
        for (Partido p : serie) {
            golesA += p.getGolesDe(a);
            golesB += p.getGolesDe(b);
        }
        if (golesA != golesB) {
            return golesA > golesB ? a : b;
        }
        Partido ultimo = serie.get(serie.size() - 1);
        if (ultimo.tienePenales() && ultimo.getPenalesLocal() != ultimo.getPenalesVisitante()) {
            return ultimo.getPenalesLocal() > ultimo.getPenalesVisitante() ? ultimo.getIdLocal() : ultimo.getIdVisitante();
        }
        if (fase.isVentajaDeportiva() && !esFinal) {
            return mejorSembrado(fase, a, b);
        }
        return -1;
    }

    /**
     * Tells whether saving this result requires penalties: a drawn single knockout match, or a second leg with a
     * level aggregate.
     *
     * @param p              match being saved
     * @param golesLocal     new home goals
     * @param golesVisitante new away goals
     * @return {@code true} if penalties must be recorded
     */
    public boolean requierePenales(Partido p, int golesLocal, int golesVisitante) {
        if (!p.isEliminatorio()) {
            return false;
        }
        Fase fase = campeonato.getFases().get(p.getIndiceFase());
        if (p.getPierna() == 1) {
            return false;
        }
        if (p.getPierna() == 2) {
            ArrayList<Partido> serie = partidosDeSerie(p.getSerie());
            Partido ida = serie.get(0);
            if (!ida.isJugado()) {
                return false;
            }
            int globalLocal = golesLocal + ida.getGolesDe(p.getIdLocal());
            int globalVisitante = golesVisitante + ida.getGolesDe(p.getIdVisitante());
            if (globalLocal != globalVisitante) {
                return false;
            }
        } else if (golesLocal != golesVisitante) {
            return false;
        }
        boolean esFinal = fase.getTipo() == TipoFase.ELIMINATORIA && esFinal(fase, p.getIndiceFase(), p.getRonda());
        return !(fase.isVentajaDeportiva() && !esFinal);
    }

    private int mejorSembrado(Fase fase, int a, int b) {
        int posA = fase.getParticipantes().indexOf(a);
        int posB = fase.getParticipantes().indexOf(b);
        if (posA == -1) {
            return b;
        }
        if (posB == -1) {
            return a;
        }
        return posA < posB ? a : b;
    }

    private void generarRondaEliminatoria(Fase fase, int indiceFase, int ronda) {
        ArrayList<Integer> entrantes = entrantesDeRonda(fase, indiceFase, ronda);
        int cantidad = entrantes.size();
        String nombre = fase.getMaxRondas() == 1 ? fase.getNombre() : GeneradorFixture.nombreRonda(cantidad);
        boolean idaYVuelta = fase.isIdaYVuelta() && !(cantidad == 2 && fase.isFinalUnica());

        for (int i = 0; i + 1 < cantidad; i += 2) {
            int a = entrantes.get(i);
            int b = entrantes.get(i + 1);
            if (a == Fase.LIBRE || b == Fase.LIBRE) {
                continue;
            }
            int mejor = mejorSembrado(fase, a, b);
            int peor = (mejor == a) ? b : a;
            String clave = claveSerie(indiceFase, ronda, i / 2);
            if (idaYVuelta) {
                // The better seed plays the second leg at home.
                Partido ida = nuevoPartido(indiceFase, peor, mejor, ronda, nombre + " (ida)");
                ida.setPierna(1);
                Partido vuelta = nuevoPartido(indiceFase, mejor, peor, ronda, nombre + " (vuelta)");
                vuelta.setPierna(2);
                for (Partido p : new Partido[]{ida, vuelta}) {
                    p.setSerie(clave);
                    p.setEliminatorio(true);
                }
            } else {
                Partido unico = nuevoPartido(indiceFase, mejor, peor, ronda, nombre);
                unico.setSerie(clave);
                unico.setEliminatorio(true);
            }
        }
    }

    private HashMap<Integer, Integer> derrotas(Fase fase, int indiceFase) {
        HashMap<Integer, Integer> derrotas = new HashMap<>();
        for (int id : fase.getParticipantes()) {
            derrotas.put(id, 0);
        }
        for (Partido p : campeonato.partidosDeFase(indiceFase)) {
            int ganador = p.getGanador();
            if (ganador != -1) {
                int perdedor = p.getRival(ganador);
                derrotas.put(perdedor, derrotas.get(perdedor) + 1);
            }
        }
        return derrotas;
    }

    /** Returns the round in which each team first lost, used to order the losers' bracket. */
    private HashMap<Integer, Integer> rondaDePrimeraDerrota(int indiceFase) {
        HashMap<Integer, Integer> ronda = new HashMap<>();
        for (Partido p : campeonato.partidosDeFase(indiceFase)) {
            int ganador = p.getGanador();
            if (ganador != -1) {
                int perdedor = p.getRival(ganador);
                if (!ronda.containsKey(perdedor) || ronda.get(perdedor) > p.getRonda()) {
                    ronda.put(perdedor, p.getRonda());
                }
            }
        }
        return ronda;
    }

    /**
     * Lists the teams still alive on one side of a double-elimination bracket.
     *
     * @param fase       double-elimination phase
     * @param indiceFase phase index
     * @param perdidas   {@code 0} for the winners' side, {@code 1} for the losers' side
     * @return the active teams with exactly that number of losses
     */
    public ArrayList<Integer> vivosDoble(Fase fase, int indiceFase, int perdidas) {
        HashMap<Integer, Integer> derrotas = derrotas(fase, indiceFase);
        ArrayList<Integer> lista = new ArrayList<>();
        for (int id : fase.getCuadro()) {
            if (id == Fase.LIBRE) {
                continue;
            }
            Equipo e = campeonato.buscarEquipo(id);
            if (e != null && !e.isRetirado() && derrotas.get(id) == perdidas) {
                lista.add(id);
            }
        }
        return lista;
    }

    /**
     * Returns the champion of a double-elimination phase.
     *
     * @param fase       double-elimination phase
     * @param indiceFase phase index
     * @return the champion id, or {@code -1} if not decided
     */
    public int campeonDoble(Fase fase, int indiceFase) {
        ArrayList<Integer> ganadores = vivosDoble(fase, indiceFase, 0);
        ArrayList<Integer> perdedores = vivosDoble(fase, indiceFase, 1);
        if (ganadores.size() + perdedores.size() == 1) {
            return ganadores.isEmpty() ? perdedores.get(0) : ganadores.get(0);
        }
        if (!fase.isConReinicio()) {
            for (Partido p : campeonato.partidosDeFase(indiceFase)) {
                if (LLAVE_GRAN_FINAL.equals(p.getLlave()) && p.getGanador() != -1) {
                    return p.getGanador();
                }
            }
        }
        return -1;
    }

    private void generarRondaDoble(Fase fase, int indiceFase, int ronda) {
        ArrayList<Integer> ganadores = vivosDoble(fase, indiceFase, 0);
        ArrayList<Integer> perdedores = vivosDoble(fase, indiceFase, 1);

        if (ganadores.size() == 1 && perdedores.size() == 1) {
            crearPartidoDoble(indiceFase, ronda, ganadores.get(0), perdedores.get(0), "Gran final", LLAVE_GRAN_FINAL);
            return;
        }
        if (ganadores.isEmpty() && perdedores.size() == 2) {
            crearPartidoDoble(indiceFase, ronda, perdedores.get(0), perdedores.get(1),
                    "Gran final (partido de desempate)", LLAVE_GRAN_FINAL);
            return;
        }

        // 1. Winners' bracket.
        if (ganadores.size() > 1) {
            String nombre = ganadores.size() == 2 ? "Final de ganadores" : "Ronda " + ronda + " - Ganadores";
            ArrayList<Integer> orden = (ronda == 1) ? fase.getCuadro() : ganadores;
            for (int i = 0; i + 1 < orden.size(); i += 2) {
                int a = orden.get(i);
                int b = orden.get(i + 1);
                if (a != Fase.LIBRE && b != Fase.LIBRE) {
                    crearPartidoDoble(indiceFase, ronda, a, b, nombre, LLAVE_GANADORES);
                }
            }
        }

        // 2. Losers' bracket: teams that fell earlier face those that just fell.
        if (perdedores.size() > 1) {
            HashMap<Integer, Integer> caida = rondaDePrimeraDerrota(indiceFase);
            ArrayList<Integer> cuadro = fase.getCuadro();
            perdedores.sort((x, y) -> {
                int c = Integer.compare(caida.get(x), caida.get(y));
                return c != 0 ? c : Integer.compare(cuadro.indexOf(x), cuadro.indexOf(y));
            });
            String nombre = (perdedores.size() == 2 && ganadores.size() <= 1)
                    ? "Final de perdedores" : "Ronda " + ronda + " - Perdedores";
            int n = perdedores.size();
            for (int i = 0; i < n / 2; i++) {
                crearPartidoDoble(indiceFase, ronda, perdedores.get(i), perdedores.get(n - 1 - i), nombre, LLAVE_PERDEDORES);
            }
        }
    }

    private void crearPartidoDoble(int indiceFase, int ronda, int local, int visitante, String nombre, String llave) {
        Partido p = nuevoPartido(indiceFase, local, visitante, ronda, nombre);
        p.setLlave(llave);
        p.setEliminatorio(true);
    }

    private void generarRondaSuiza(Fase fase, int indiceFase, int ronda) {
        ArrayList<Integer> activos = new ArrayList<>();
        for (int id : fase.getParticipantes()) {
            if (!campeonato.buscarEquipo(id).isRetirado()) {
                activos.add(id);
            }
        }
        ArrayList<Partido> partidosFase = campeonato.partidosDeFase(indiceFase);
        ArrayList<Integer> orden = (ronda == 1) ? activos : ids(tabla.calcular(partidosFase, activos));

        HashMap<Integer, Integer> jugados = new HashMap<>();
        HashMap<Integer, Integer> localias = new HashMap<>();
        HashSet<String> enfrentados = new HashSet<>();
        for (int id : orden) {
            jugados.put(id, 0);
            localias.put(id, 0);
        }
        for (Partido p : partidosFase) {
            jugados.merge(p.getIdLocal(), 1, Integer::sum);
            jugados.merge(p.getIdVisitante(), 1, Integer::sum);
            localias.merge(p.getIdLocal(), 1, Integer::sum);
            enfrentados.add(claveCruce(p.getIdLocal(), p.getIdVisitante()));
        }

        // 1. Odd number of teams: the lowest-ranked team that has not rested yet gets a bye.
        if (orden.size() % 2 == 1) {
            int descansa = orden.get(orden.size() - 1);
            for (int i = orden.size() - 1; i >= 0; i--) {
                int id = orden.get(i);
                if (jugados.get(id) == ronda - 1) {
                    descansa = id;
                    break;
                }
            }
            orden.remove(Integer.valueOf(descansa));
        }

        ArrayList<int[]> cruces = null;
        // 2. Pairings: in the first round the top half of the draw faces the bottom half; later, repeat
        // opponents are avoided when possible.
        if (ronda == 1) {
            cruces = new ArrayList<>();
            int mitad = orden.size() / 2;
            for (int i = 0; i < mitad; i++) {
                cruces.add(new int[]{orden.get(i), orden.get(i + mitad)});
            }
        } else {
            contadorBusqueda = 0;
            cruces = emparejarSinRepetir(orden, enfrentados);
            if (cruces == null) {
                // A repeat cannot be avoided, so teams are paired in table order.
                cruces = new ArrayList<>();
                for (int i = 0; i + 1 < orden.size(); i += 2) {
                    cruces.add(new int[]{orden.get(i), orden.get(i + 1)});
                }
            }
        }

        // 3. The team with fewer home matches plays at home.
        for (int[] cruce : cruces) {
            int local = cruce[0];
            int visitante = cruce[1];
            if (localias.get(visitante) < localias.get(local)) {
                local = cruce[1];
                visitante = cruce[0];
            }
            nuevoPartido(indiceFase, local, visitante, ronda, "Ronda " + ronda);
        }
    }

    private int contadorBusqueda;

    /**
     * Pairs each team with the best-ranked team it has not met, by backtracking; gives up after 200 000 steps and
     * returns {@code null}.
     */
    private ArrayList<int[]> emparejarSinRepetir(ArrayList<Integer> pendientes, HashSet<String> enfrentados) {
        if (pendientes.isEmpty()) {
            return new ArrayList<>();
        }
        if (++contadorBusqueda > 200000) {
            return null;
        }
        int a = pendientes.get(0);
        for (int j = 1; j < pendientes.size(); j++) {
            int b = pendientes.get(j);
            if (enfrentados.contains(claveCruce(a, b))) {
                continue;
            }
            ArrayList<Integer> resto = new ArrayList<>(pendientes);
            resto.remove(Integer.valueOf(a));
            resto.remove(Integer.valueOf(b));
            ArrayList<int[]> solucion = emparejarSinRepetir(resto, enfrentados);
            if (solucion != null) {
                solucion.add(0, new int[]{a, b});
                return solucion;
            }
        }
        return null;
    }

    private static String claveCruce(int a, int b) {
        return Math.min(a, b) + "-" + Math.max(a, b);
    }

    /**
     * Fingerprints what a match decides, its table order or the winner of its tie; if it changes, later rounds
     * become wrong.
     */
    private String huella(Partido p) {
        int indice = p.getIndiceFase();
        Fase fase = campeonato.getFases().get(indice);
        switch (fase.getTipo()) {
            case LIGA:
            case SUIZO:
                return ids(tablaDeFase(indice)).toString();
            case GRUPOS:
                String texto = "";
                for (int g = 0; g < fase.getGrupos().size(); g++) {
                    texto += ids(tablaDeGrupo(indice, g)).toString();
                }
                return texto;
            case ELIMINATORIA:
                return "" + ganadorSerie(fase, indice, p.getSerie(), esFinal(fase, indice, p.getRonda()));
            default:
                return "" + p.getGanador();
        }
    }

    /**
     * Tells whether applying the new data changes who advances while rounds after this match already exist.
     *
     * @param partido     stored match
     * @param datosNuevos edited data
     * @return {@code true} if later rounds would have to be discarded
     */
    public boolean afectaRondasPosteriores(Partido partido, Partido datosNuevos) {
        if (partido.getPaso() >= campeonato.getPasoActual()) {
            return false;
        }
        Partido respaldo = new Partido();
        respaldo.copiarDatosDe(partido);
        String antes = huella(partido);
        partido.copiarDatosDe(datosNuevos);
        String despues = huella(partido);
        partido.copiarDatosDe(respaldo);
        return !antes.equals(despues);
    }

    /**
     * Applies the edited data to a match. Editing the last phase of a finished championship clears the champion,
     * which is confirmed again by advancing.
     *
     * @param partido             stored match
     * @param datosNuevos         edited data
     * @param deshacerPosteriores whether to delete later rounds and phases so they are generated again
     */
    public void aplicarEdicion(Partido partido, Partido datosNuevos, boolean deshacerPosteriores) {
        if (deshacerPosteriores) {
            deshacerDesdePaso(partido.getPaso());
        }
        partido.copiarDatosDe(datosNuevos);
        if (campeonato.isTerminado() && partido.getIndiceFase() == campeonato.getFases().size() - 1) {
            campeonato.setIdCampeon(Campeonato.SIN_CAMPEON);
        }
    }

    /**
     * Deletes the matches and phases generated after a step and clears the champion.
     *
     * @param paso last step to keep
     */
    public void deshacerDesdePaso(int paso) {
        campeonato.getPartidos().removeIf(p -> p.getPaso() > paso);
        campeonato.getFases().removeIf(f -> f.getPasoInicio() > paso);
        campeonato.setPasoActual(paso);
        campeonato.setIdCampeon(Campeonato.SIN_CAMPEON);
    }

    /**
     * Records a 3-0 walkover on a match that carries its own team ids.
     *
     * @param p         match to update
     * @param idGanador team awarded the win
     * @param motivo    text stored in the observations
     */
    public static void darWalkover(Partido p, int idGanador, String motivo) {
        darWalkover(p, p.getIdLocal(), idGanador, motivo);
    }

    /**
     * Records a 3-0 walkover in favour of {@code idGanador}. The home id is passed separately because the editor
     * works on a copy of the match data that has no team ids.
     *
     * @param p         match data to update
     * @param idLocal   home team of the real match
     * @param idGanador team awarded the win
     * @param motivo    text stored in the observations
     */
    public static void darWalkover(Partido p, int idLocal, int idGanador, String motivo) {
        p.reiniciarResultado();
        p.setEstado(EstadoPartido.JUGADO);
        p.setWalkover(true);
        if (idLocal == idGanador) {
            p.setGolesLocal(3);
        } else {
            p.setGolesVisitante(3);
        }
        p.setObservaciones(motivo);
    }

    /**
     * Removes a team before the start; after the start the team is withdrawn instead: its pending matches of the
     * current phase are lost 0-3 by walkover and it is left out of new pairings.
     *
     * @param equipo team to remove or withdraw
     * @return the message for the user
     */
    public String retirarEquipo(Equipo equipo) {
        if (!campeonato.isIniciado()) {
            campeonato.getEquipos().remove(equipo);
            return "Equipo '" + equipo.getNombreEquipo() + "' eliminado.";
        }
        equipo.setRetirado(true);
        int indiceActual = campeonato.getFases().size() - 1;
        int cantidad = 0;
        for (Partido p : campeonato.getPartidos()) {
            if (!p.isJugado() && p.involucra(equipo.getId()) && p.getIndiceFase() == indiceActual) {
                darWalkover(p, p.getRival(equipo.getId()), "W.O. por retiro de " + equipo.getNombreEquipo());
                cantidad++;
            }
        }
        return "Equipo '" + equipo.getNombreEquipo() + "' retirado. " + (cantidad == 0 ? "No tenía partidos pendientes."
                : (cantidad == 1 ? "1 partido pendiente se dio" : cantidad + " partidos pendientes se dieron")
                        + " por W.O. 3-0 a favor del rival.");
    }
}
