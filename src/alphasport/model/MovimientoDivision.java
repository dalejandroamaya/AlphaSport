package alphasport.model;

import java.io.Serializable;
import java.util.List;

/**
 * Promotion or relegation of a team at a season change in a league with divisions. The new season stores it as
 * the record of why the team is in its division: where it came from, where it went and where it finished.
 *
 * @param idEquipo          team id in the new season
 * @param nombreEquipo      team name
 * @param divisionAnterior  previous division: 0 = Liga A, 1 = Liga B...
 * @param divisionNueva     new division
 * @param puesto            final position in its division in the previous season
 * @param temporadaAnterior name of the closed season
 */
public record MovimientoDivision(int idEquipo, String nombreEquipo, int divisionAnterior, int divisionNueva, int puesto,
        String temporadaAnterior) implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Tells whether the team was promoted; a lower division number is a higher division.
     *
     * @return {@code true} for a promotion
     */
    public boolean isAscenso() {
        return divisionNueva < divisionAnterior;
    }

    /**
     * Returns the same movement with the team's id in another championship, used when copying teams.
     *
     * @param otroId team id in the other championship
     * @return the movement with that id
     */
    public MovimientoDivision conEquipo(int otroId) {
        return new MovimientoDivision(otroId, nombreEquipo, divisionAnterior, divisionNueva, puesto, temporadaAnterior);
    }

    /**
     * Summarizes the movements as «Suben a la Liga A: X. Bajan a la Liga B: Y.» for each pair of divisions.
     *
     * @param movimientos movements of the season
     * @return the summary, or {@code ""} if there are none
     */
    public static String resumen(List<MovimientoDivision> movimientos) {
        StringBuilder texto = new StringBuilder();
        int ultima = movimientos.stream().mapToInt(m -> Math.max(m.divisionAnterior(), m.divisionNueva())).max().orElse(0);
        for (int d = 0; d < ultima; d++) {
            int arriba = d;
            List<String> suben = movimientos.stream().filter(m -> m.isAscenso() && m.divisionNueva() == arriba)
                    .map(MovimientoDivision::nombreEquipo).toList();
            List<String> bajan = movimientos.stream().filter(m -> !m.isAscenso() && m.divisionAnterior() == arriba)
                    .map(MovimientoDivision::nombreEquipo).toList();
            if (suben.isEmpty() && bajan.isEmpty()) {
                continue;
            }
            texto.append(texto.length() == 0 ? "" : " ")
                    .append("Suben a la ").append(ConfiguracionTorneo.nombreDivision(d)).append(": ").append(String.join(", ", suben))
                    .append(". Bajan a la ").append(ConfiguracionTorneo.nombreDivision(d + 1)).append(": ").append(String.join(", ", bajan)).append(".");
        }
        return texto.toString();
    }
}
