package alphasport.model;

import java.io.Serializable;
import java.util.ArrayList;

/**
 * Stage of a {@link Campeonato}, such as the regular season, the group stage or a bracket, organized by its
 * {@link TipoFase}. Each {@link Partido} stores the index of the phase it belongs to.
 */
public class Fase implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Empty slot in a bracket; the rival advances directly. */
    public static final int LIBRE = -2;

    private String nombre;
    private TipoFase tipo;
    private int pasoInicio;
    private boolean idaYVuelta;
    private boolean finalUnica = true;
    private boolean ventajaDeportiva;
    // Knockout: 0 = until a single winner is left.
    private int maxRondas;
    private int rondasSuizo;
    private boolean conReinicio;

    // Teams of the phase ordered by seed, best first.
    private ArrayList<Integer> participantes = new ArrayList<>();
    // Group stage: team ids of each group (A, B, C...).
    private ArrayList<ArrayList<Integer>> grupos = new ArrayList<>();
    // Knockout: bracket order in the first round (LIBRE = no rival).
    private ArrayList<Integer> cuadro = new ArrayList<>();
    // True when the groups are league divisions (Liga A, Liga B...) rather than drawn groups.
    private boolean divisiones;

    public Fase() {
    }

    /**
     * Creates a phase.
     *
     * @param nombre phase name
     * @param tipo   how its matches are organized
     */
    public Fase(String nombre, TipoFase tipo) {
        this.nombre = nombre;
        this.tipo = tipo;
    }

    /**
     * Returns the letter of a group: {@code A} for index {@code 0}, and so on.
     *
     * @param indice group index
     * @return the group letter
     */
    public static String letraGrupo(int indice) {
        return String.valueOf((char) ('A' + indice));
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public TipoFase getTipo() {
        return tipo;
    }

    public void setTipo(TipoFase tipo) {
        this.tipo = tipo;
    }

    public int getPasoInicio() {
        return pasoInicio;
    }

    public void setPasoInicio(int pasoInicio) {
        this.pasoInicio = pasoInicio;
    }

    public boolean isIdaYVuelta() {
        return idaYVuelta;
    }

    public void setIdaYVuelta(boolean idaYVuelta) {
        this.idaYVuelta = idaYVuelta;
    }

    public boolean isFinalUnica() {
        return finalUnica;
    }

    public void setFinalUnica(boolean finalUnica) {
        this.finalUnica = finalUnica;
    }

    public boolean isVentajaDeportiva() {
        return ventajaDeportiva;
    }

    public void setVentajaDeportiva(boolean ventajaDeportiva) {
        this.ventajaDeportiva = ventajaDeportiva;
    }

    public int getMaxRondas() {
        return maxRondas;
    }

    public void setMaxRondas(int maxRondas) {
        this.maxRondas = maxRondas;
    }

    public int getRondasSuizo() {
        return rondasSuizo;
    }

    public void setRondasSuizo(int rondasSuizo) {
        this.rondasSuizo = rondasSuizo;
    }

    public boolean isConReinicio() {
        return conReinicio;
    }

    public void setConReinicio(boolean conReinicio) {
        this.conReinicio = conReinicio;
    }

    public ArrayList<Integer> getParticipantes() {
        return participantes;
    }

    public void setParticipantes(ArrayList<Integer> participantes) {
        this.participantes = participantes;
    }

    public ArrayList<ArrayList<Integer>> getGrupos() {
        return grupos;
    }

    public void setGrupos(ArrayList<ArrayList<Integer>> grupos) {
        this.grupos = grupos;
    }

    public ArrayList<Integer> getCuadro() {
        return cuadro;
    }

    public void setCuadro(ArrayList<Integer> cuadro) {
        this.cuadro = cuadro;
    }

    public boolean isDivisiones() {
        return divisiones;
    }

    public void setDivisiones(boolean divisiones) {
        this.divisiones = divisiones;
    }

    /**
     * Returns the group name to show: «Liga B» in a league with divisions, «Grupo B» in the other formats.
     *
     * @param indice group index
     * @return the group name
     */
    public String nombreGrupo(int indice) {
        return (divisiones ? "Liga " : "Grupo ") + letraGrupo(indice);
    }

    @Override
    public String toString() {
        return nombre;
    }
}
