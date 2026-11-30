package alphasport.model;

import java.io.Serializable;

/**
 * [REQ-07] A fan's vote for a {@link Jugador} in a {@link Partido}: a whole score from 1 to 10. The device is an
 * anonymous id, not personal data, that prevents voting twice for the same player in the same match from the same
 * browser or computer.
 */
public class VotoJugador implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Lowest score a vote can give. */
    public static final int MINIMO = 1;
    /** Highest score a vote can give. */
    public static final int MAXIMO = 10;

    private final int idJugador;
    private final int valor;
    private final String dispositivo;
    // Vote timestamp in milliseconds since 1970.
    private final long fecha;

    /**
     * Creates a vote.
     *
     * @param idJugador   rated player id
     * @param valor       score from {@value #MINIMO} to {@value #MAXIMO}
     * @param dispositivo anonymous device id
     * @param fecha       timestamp in milliseconds since 1970
     */
    public VotoJugador(int idJugador, int valor, String dispositivo, long fecha) {
        this.idJugador = idJugador;
        this.valor = valor;
        this.dispositivo = dispositivo;
        this.fecha = fecha;
    }

    public int getIdJugador() {
        return idJugador;
    }

    public int getValor() {
        return valor;
    }

    public String getDispositivo() {
        return dispositivo;
    }

    public long getFecha() {
        return fecha;
    }

    /**
     * Returns an independent copy, used by {@link Partido#copiarDatosDe} when editing the match.
     *
     * @return the copy
     */
    public VotoJugador copia() {
        return new VotoJugador(idJugador, valor, dispositivo, fecha);
    }
}