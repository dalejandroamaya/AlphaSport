package alphasport.model;

import java.io.Serializable;
import java.util.ArrayList;

/**
 * Configurable rules of a {@link Campeonato}: points, legs, group sizes, playoffs, Swiss rounds, divisions and the
 * {@link CriterioDesempate} order. Not every rule applies to every {@link TipoFormato}; the new-championship dialog
 * shows only the relevant ones.
 */
public class ConfiguracionTorneo implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Short-tournament playoff played as a bracket. */
    public static final String PLAYOFF_LLAVE = "LLAVE";
    /** Short-tournament playoff played as quadrangular groups. */
    public static final String PLAYOFF_CUADRANGULARES = "CUADRANGULARES";

    private int puntosVictoria = 3;
    private int puntosEmpate = 1;

    // League, groups and regular season.
    private boolean idaYVuelta = false;

    // Knockout rounds.
    private boolean eliminatoriaIdaYVuelta = false;
    private boolean finalUnica = true;
    private boolean sorteoAleatorio = true;

    // Groups plus knockout.
    private int tamanoGrupo = 4;
    private int clasificadosPorGrupo = 2;

    // Short tournament.
    private int clasificadosPlayoff = 8;
    private String tipoPlayoff = PLAYOFF_LLAVE;
    private boolean ventajaDeportiva = true;

    // Swiss system.
    private int rondasSuizo = 8;
    private int directosSuizo = 8;
    private int repechajeSuizo = 16;

    // Double elimination.
    private boolean granFinalConReinicio = true;

    /** Maximum number of divisions in a league with divisions (Liga A, Liga B...). */
    public static final int MAXIMO_DIVISIONES = 6;
    // Older files store 0, read as a single division.
    private int divisiones = 1;
    // Teams promoted and relegated between divisions each season.
    private int ascensos = 2;

    private ArrayList<CriterioDesempate> criterios = new ArrayList<>();

    /** Creates the default configuration: 3 and 1 points, single legs and the default tiebreakers. */
    public ConfiguracionTorneo() {
        criterios.add(CriterioDesempate.DIFERENCIA_GOLES);
        criterios.add(CriterioDesempate.GOLES_A_FAVOR);
        criterios.add(CriterioDesempate.ENFRENTAMIENTO_DIRECTO);
        criterios.add(CriterioDesempate.FAIR_PLAY);
        criterios.add(CriterioDesempate.SORTEO);
    }

    /**
     * Describes the rules that apply to a format, one per line, ending with the tiebreakers.
     *
     * @param formato championship format
     * @return the summary text
     */
    public String resumen(TipoFormato formato) {
        String texto = "Puntos: victoria " + puntosVictoria + ", empate " + puntosEmpate + "\n";
        switch (formato) {
            case LIGA:
                texto += idaYVuelta ? "A ida y vuelta (doble round-robin)\n" : "A una sola vuelta\n";
                if (getDivisiones() > 1) {
                    texto += getDivisiones() + " divisiones (" + nombreDivision(0) + " a " + nombreDivision(getDivisiones() - 1)
                            + "): cada una es una liga aparte; el campeón es el primero de la " + nombreDivision(0) + "\n";
                    texto += getAscensos() == 0 ? "Sin ascensos ni descensos\n"
                            : "En la siguiente temporada ascienden los " + getAscensos() + " primeros y descienden los "
                            + getAscensos() + " últimos de cada división\n";
                }
                break;
            case ELIMINACION_DIRECTA:
                texto += textoEliminatoria();
                break;
            case GRUPOS_Y_ELIMINATORIA:
                texto += "Grupos de " + tamanoGrupo + " equipos, clasifican " + clasificadosPorGrupo
                        + " por grupo\n";
                texto += idaYVuelta ? "Grupos a ida y vuelta\n" : "Grupos a una vuelta\n";
                texto += textoEliminatoria();
                break;
            case TORNEO_CORTO:
                texto += idaYVuelta ? "Fase regular a ida y vuelta\n" : "Fase regular a una vuelta\n";
                texto += "Clasifican " + clasificadosPlayoff + " a "
                        + (PLAYOFF_CUADRANGULARES.equals(tipoPlayoff) ? "cuadrangulares" : "liguilla (llave)") + "\n";
                texto += textoEliminatoria();
                if (ventajaDeportiva) {
                    texto += "Empate en el global: avanza el mejor ubicado en la tabla\n";
                }
                break;
            case SUIZO:
                texto += rondasSuizo + " rondas. Pasan directo los " + directosSuizo + " primeros";
                texto += repechajeSuizo > 0 ? "; del " + (directosSuizo + 1) + " al "
                        + (directosSuizo + repechajeSuizo) + " juegan repechaje\n" : "\n";
                texto += textoEliminatoria();
                break;
            case DOBLE_ELIMINACION:
                texto += granFinalConReinicio
                        ? "Gran final con reinicio (si gana el de perdedores se juega otro partido)\n"
                        : "Gran final a un solo partido\n";
                break;
        }
        texto += "Desempate (despues de los puntos):";
        for (int i = 0; i < criterios.size(); i++) {
            texto += "\n   " + (i + 1) + ". " + criterios.get(i).getDescripcion();
        }
        return texto;
    }

    private String textoEliminatoria() {
        String texto = eliminatoriaIdaYVuelta ? "Eliminatorias a ida y vuelta" : "Eliminatorias a partido unico";
        if (eliminatoriaIdaYVuelta) {
            texto += finalUnica ? " (final a partido unico)" : " (final tambien a ida y vuelta)";
        }
        texto += sorteoAleatorio ? "\nCruces por sorteo\n" : "\nCruces segun orden de registro\n";
        return texto;
    }

    public int getPuntosVictoria() {
        return puntosVictoria;
    }

    public void setPuntosVictoria(int puntosVictoria) {
        this.puntosVictoria = puntosVictoria;
    }

    public int getPuntosEmpate() {
        return puntosEmpate;
    }

    public void setPuntosEmpate(int puntosEmpate) {
        this.puntosEmpate = puntosEmpate;
    }

    public boolean isIdaYVuelta() {
        return idaYVuelta;
    }

    public void setIdaYVuelta(boolean idaYVuelta) {
        this.idaYVuelta = idaYVuelta;
    }

    public boolean isEliminatoriaIdaYVuelta() {
        return eliminatoriaIdaYVuelta;
    }

    public void setEliminatoriaIdaYVuelta(boolean eliminatoriaIdaYVuelta) {
        this.eliminatoriaIdaYVuelta = eliminatoriaIdaYVuelta;
    }

    public boolean isFinalUnica() {
        return finalUnica;
    }

    public void setFinalUnica(boolean finalUnica) {
        this.finalUnica = finalUnica;
    }

    public boolean isSorteoAleatorio() {
        return sorteoAleatorio;
    }

    public void setSorteoAleatorio(boolean sorteoAleatorio) {
        this.sorteoAleatorio = sorteoAleatorio;
    }

    public int getTamanoGrupo() {
        return tamanoGrupo;
    }

    public void setTamanoGrupo(int tamanoGrupo) {
        this.tamanoGrupo = tamanoGrupo;
    }

    public int getClasificadosPorGrupo() {
        return clasificadosPorGrupo;
    }

    public void setClasificadosPorGrupo(int clasificadosPorGrupo) {
        this.clasificadosPorGrupo = clasificadosPorGrupo;
    }

    public int getClasificadosPlayoff() {
        return clasificadosPlayoff;
    }

    public void setClasificadosPlayoff(int clasificadosPlayoff) {
        this.clasificadosPlayoff = clasificadosPlayoff;
    }

    public String getTipoPlayoff() {
        return tipoPlayoff;
    }

    public void setTipoPlayoff(String tipoPlayoff) {
        this.tipoPlayoff = tipoPlayoff;
    }

    public boolean isVentajaDeportiva() {
        return ventajaDeportiva;
    }

    public void setVentajaDeportiva(boolean ventajaDeportiva) {
        this.ventajaDeportiva = ventajaDeportiva;
    }

    public int getRondasSuizo() {
        return rondasSuizo;
    }

    public void setRondasSuizo(int rondasSuizo) {
        this.rondasSuizo = rondasSuizo;
    }

    public int getDirectosSuizo() {
        return directosSuizo;
    }

    public void setDirectosSuizo(int directosSuizo) {
        this.directosSuizo = directosSuizo;
    }

    public int getRepechajeSuizo() {
        return repechajeSuizo;
    }

    public void setRepechajeSuizo(int repechajeSuizo) {
        this.repechajeSuizo = repechajeSuizo;
    }

    public boolean isGranFinalConReinicio() {
        return granFinalConReinicio;
    }

    public void setGranFinalConReinicio(boolean granFinalConReinicio) {
        this.granFinalConReinicio = granFinalConReinicio;
    }

    /**
     * Returns the number of league divisions.
     *
     * @return from {@code 1} (a normal league) to {@link #MAXIMO_DIVISIONES}
     */
    public int getDivisiones() {
        return Math.max(1, Math.min(MAXIMO_DIVISIONES, divisiones));
    }

    public void setDivisiones(int divisiones) {
        this.divisiones = Math.max(1, Math.min(MAXIMO_DIVISIONES, divisiones));
    }

    /**
     * Returns how many teams are promoted (and relegated) between two divisions at the next season.
     *
     * @return the number of teams, never negative
     */
    public int getAscensos() {
        return Math.max(0, ascensos);
    }

    public void setAscensos(int ascensos) {
        this.ascensos = Math.max(0, ascensos);
    }

    /**
     * Returns the name of a division: «Liga A», «Liga B»...
     *
     * @param indice division index
     * @return the division name
     */
    public static String nombreDivision(int indice) {
        return "Liga " + Fase.letraGrupo(indice);
    }

    public ArrayList<CriterioDesempate> getCriterios() {
        return criterios;
    }

    public void setCriterios(ArrayList<CriterioDesempate> criterios) {
        this.criterios = criterios;
    }
}
