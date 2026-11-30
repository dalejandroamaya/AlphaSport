package alphasport.model;

import java.io.Serializable;

/**
 * Goal scored in a {@link Partido}: scorer, minute and optional assistant. An own goal is scored by a rival player
 * and counts for {@code idEquipo}. Like {@link Tarjeta} and {@link Cambio}, it keeps copies of names and numbers in
 * case the players are edited or deleted. Matches saved before this class existed simply have no per-player goals,
 * so older {@code .dat} files stay compatible.
 */
public class Gol implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Value of {@link #getIdAsistente()} when the goal had no assist. */
    public static final int SIN_ASISTENCIA = 0;

    // Team credited with the goal.
    private int idEquipo;
    // 0 = no minute.
    private int minuto;
    // Own goal: the scorer belongs to the rival team.
    private boolean enContra;
    private int idAutor;
    private String nombreAutor;
    private int dorsalAutor;
    private int idAsistente = SIN_ASISTENCIA;
    private String nombreAsistente = "";
    private int dorsalAsistente;

    public Gol() {
    }

    /**
     * Creates a goal; an own goal never keeps an assistant.
     *
     * @param idEquipo  team credited with the goal
     * @param minuto    minute, or {@code 0} if unknown
     * @param autor     scorer
     * @param enContra  whether it is an own goal
     * @param asistente assistant, or {@code null}
     */
    public Gol(int idEquipo, int minuto, Jugador autor, boolean enContra, Jugador asistente) {
        this.idEquipo = idEquipo;
        this.minuto = minuto;
        this.enContra = enContra;
        this.idAutor = autor.getId();
        this.nombreAutor = autor.getNombre();
        this.dorsalAutor = autor.getDorsal();
        if (asistente != null && !enContra) {
            this.idAsistente = asistente.getId();
            this.nombreAsistente = asistente.getNombre();
            this.dorsalAsistente = asistente.getDorsal();
        }
    }

    /**
     * Returns an independent copy of this goal.
     *
     * @return the copy
     */
    public Gol copia() {
        Gol g = new Gol();
        g.idEquipo = idEquipo;
        g.minuto = minuto;
        g.enContra = enContra;
        g.idAutor = idAutor;
        g.nombreAutor = nombreAutor;
        g.dorsalAutor = dorsalAutor;
        g.idAsistente = idAsistente;
        g.nombreAsistente = nombreAsistente;
        g.dorsalAsistente = dorsalAsistente;
        return g;
    }

    public int getIdEquipo() {
        return idEquipo;
    }

    public int getMinuto() {
        return minuto;
    }

    public boolean isEnContra() {
        return enContra;
    }

    public int getIdAutor() {
        return idAutor;
    }

    public String getNombreAutor() {
        return nombreAutor;
    }

    public int getDorsalAutor() {
        return dorsalAutor;
    }

    /**
     * Tells whether the goal had an assist.
     *
     * @return {@code true} if it had one
     */
    public boolean tieneAsistencia() {
        return idAsistente != SIN_ASISTENCIA;
    }

    public int getIdAsistente() {
        return idAsistente;
    }

    public String getNombreAsistente() {
        return nombreAsistente == null ? "" : nombreAsistente;
    }

    public int getDorsalAsistente() {
        return dorsalAsistente;
    }

    @Override
    public String toString() {
        return (minuto > 0 ? minuto + "' " : "") + "gol de #" + dorsalAutor + " " + nombreAutor
                + (enContra ? " (en contra)" : "") + (tieneAsistencia() ? ", asistencia de " + nombreAsistente : "");
    }
}
