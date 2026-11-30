package alphasport.model;

import java.io.Serializable;

/**
 * Card shown to a {@link Jugador} in a {@link Partido}. A red card also stores how many match days (matches of
 * the team) the player stays suspended.
 */
public class Tarjeta implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Type of a yellow card. */
    public static final String AMARILLA = "Amarilla";
    /** Type of a red card. */
    public static final String ROJA = "Roja";

    private int idEquipo;
    private int idJugador;
    // Copy in case the player is deleted later.
    private String nombreJugador;
    private int dorsal;
    private String tipo;
    private int fechasSuspension;
    // 0 = no minute recorded.
    private int minuto;

    public Tarjeta() {
    }

    /**
     * Creates a card; a yellow card never carries a suspension.
     *
     * @param idEquipo         team id
     * @param jugador          booked player
     * @param tipo             {@link #AMARILLA} or {@link #ROJA}
     * @param fechasSuspension match days of suspension for a red card
     */
    public Tarjeta(int idEquipo, Jugador jugador, String tipo, int fechasSuspension) {
        this.idEquipo = idEquipo;
        this.idJugador = jugador.getId();
        this.nombreJugador = jugador.getNombre();
        this.dorsal = jugador.getDorsal();
        this.tipo = tipo;
        this.fechasSuspension = ROJA.equals(tipo) ? fechasSuspension : 0;
    }

    public boolean isRoja() {
        return ROJA.equals(tipo);
    }

    /**
     * Returns an independent copy of this card.
     *
     * @return the copy
     */
    public Tarjeta copia() {
        Tarjeta t = new Tarjeta();
        t.idEquipo = idEquipo;
        t.idJugador = idJugador;
        t.nombreJugador = nombreJugador;
        t.dorsal = dorsal;
        t.tipo = tipo;
        t.fechasSuspension = fechasSuspension;
        t.minuto = minuto;
        return t;
    }

    public int getIdEquipo() {
        return idEquipo;
    }

    public int getIdJugador() {
        return idJugador;
    }

    public String getNombreJugador() {
        return nombreJugador;
    }

    public int getDorsal() {
        return dorsal;
    }

    public String getTipo() {
        return tipo;
    }

    public int getMinuto() {
        return minuto;
    }

    /**
     * Sets the minute; negative values become {@code 0} (no minute).
     *
     * @param minuto minute of the card
     */
    public void setMinuto(int minuto) {
        this.minuto = Math.max(0, minuto);
    }

    public int getFechasSuspension() {
        return fechasSuspension;
    }

    @Override
    public String toString() {
        return tipo + " - #" + dorsal + " " + nombreJugador
                + (isRoja() ? " (" + fechasSuspension + " fecha" + (fechasSuspension == 1 ? "" : "s") + " de suspension)" : "");
    }
}
