package alphasport.model;

import java.io.Serializable;

/**
 * Substitution made during a {@link Partido}: at the given minute one {@link Jugador} leaves and another of the
 * same team comes in. It keeps a copy of both names and shirt numbers in case the players are edited or deleted
 * later.
 */
public class Cambio implements Serializable {

    private static final long serialVersionUID = 1L;

    private int idEquipo;
    private int minuto;
    private int idSale;
    private String nombreSale;
    private int dorsalSale;
    private int idEntra;
    private String nombreEntra;
    private int dorsalEntra;

    public Cambio() {
    }

    /**
     * Creates a substitution, copying the names and numbers of both players.
     *
     * @param idEquipo team id
     * @param minuto   minute of the substitution
     * @param sale     player leaving the pitch
     * @param entra    player coming in
     */
    public Cambio(int idEquipo, int minuto, Jugador sale, Jugador entra) {
        this.idEquipo = idEquipo;
        this.minuto = minuto;
        this.idSale = sale.getId();
        this.nombreSale = sale.getNombre();
        this.dorsalSale = sale.getDorsal();
        this.idEntra = entra.getId();
        this.nombreEntra = entra.getNombre();
        this.dorsalEntra = entra.getDorsal();
    }

    /**
     * Returns an independent copy of this substitution.
     *
     * @return the copy
     */
    public Cambio copia() {
        Cambio c = new Cambio();
        c.idEquipo = idEquipo;
        c.minuto = minuto;
        c.idSale = idSale;
        c.nombreSale = nombreSale;
        c.dorsalSale = dorsalSale;
        c.idEntra = idEntra;
        c.nombreEntra = nombreEntra;
        c.dorsalEntra = dorsalEntra;
        return c;
    }

    public int getIdEquipo() {
        return idEquipo;
    }

    public int getMinuto() {
        return minuto;
    }

    public int getIdSale() {
        return idSale;
    }

    public String getNombreSale() {
        return nombreSale;
    }

    public int getDorsalSale() {
        return dorsalSale;
    }

    public int getIdEntra() {
        return idEntra;
    }

    public String getNombreEntra() {
        return nombreEntra;
    }

    public int getDorsalEntra() {
        return dorsalEntra;
    }

    @Override
    public String toString() {
        return minuto + "' sale #" + dorsalSale + " " + nombreSale + ", entra #" + dorsalEntra + " " + nombreEntra;
    }
}
