package alphasport.service;

import java.util.ArrayList;
import java.util.List;
import alphasport.model.Fase;

/**
 * Fixture utilities used by the formats and {@link MotorCampeonato}: round-robin calendars, seeding orders and
 * knockout brackets.
 */
public class GeneradorFixture {

    /**
     * Builds a round-robin calendar with the circle method, alternating home and away. With an odd number of
     * teams, one team rests on each matchday.
     *
     * @param ids        team identifiers
     * @param idaYVuelta whether to add the second leg with home and away swapped
     * @return the matchdays; each one is a list of {@code {home, away}} pairs
     */
    public static ArrayList<ArrayList<int[]>> todosContraTodos(List<Integer> ids, boolean idaYVuelta) {
        ArrayList<Integer> equipos = new ArrayList<>(ids);
        if (equipos.size() % 2 != 0) {
            equipos.add(Fase.LIBRE);
        }
        int n = equipos.size();
        ArrayList<ArrayList<int[]>> jornadas = new ArrayList<>();

        for (int ronda = 0; ronda < n - 1; ronda++) {
            ArrayList<int[]> jornada = new ArrayList<>();
            for (int i = 0; i < n / 2; i++) {
                int a = equipos.get(i);
                int b = equipos.get(n - 1 - i);
                if (a == Fase.LIBRE || b == Fase.LIBRE) {
                    continue;
                }
                boolean aEsLocal = (i == 0) ? (ronda % 2 == 0) : (i % 2 == 0);
                jornada.add(aEsLocal ? new int[]{a, b} : new int[]{b, a});
            }
            jornadas.add(jornada);
            int ultimo = equipos.remove(n - 1);
            equipos.add(1, ultimo);
        }

        if (idaYVuelta) {
            int primeraVuelta = jornadas.size();
            for (int r = 0; r < primeraVuelta; r++) {
                ArrayList<int[]> vuelta = new ArrayList<>();
                for (int[] cruce : jornadas.get(r)) {
                    vuelta.add(new int[]{cruce[1], cruce[0]});
                }
                jornadas.add(vuelta);
            }
        }
        return jornadas;
    }

    /**
     * Returns the smallest power of two that is at least {@code n}.
     *
     * @param n number of teams
     * @return the power of two
     */
    public static int siguientePotenciaDeDos(int n) {
        int p = 1;
        while (p < n) {
            p *= 2;
        }
        return p;
    }

    /**
     * Returns the seeding order of a bracket of size {@code p}, so seeds 1 and 2 can only meet in the final.
     * For {@code p = 8} it returns {@code [1, 8, 4, 5, 2, 7, 3, 6]}.
     *
     * @param p bracket size, a power of two
     * @return the seeds in bracket order
     */
    public static ArrayList<Integer> ordenSembrado(int p) {
        ArrayList<Integer> orden = new ArrayList<>();
        orden.add(1);
        if (p == 1) {
            return orden;
        }
        orden.add(2);
        int tamano = 2;
        while (tamano < p) {
            tamano *= 2;
            ArrayList<Integer> nuevo = new ArrayList<>();
            for (int semilla : orden) {
                nuevo.add(semilla);
                nuevo.add(tamano + 1 - semilla);
            }
            orden = nuevo;
        }
        return orden;
    }

    /**
     * Builds the first-round bracket from the teams in seeding order. When their number is not a power of two,
     * the best seeds face {@link Fase#LIBRE} and go straight to the second round.
     *
     * @param sembrados team identifiers, best seed first
     * @return the bracket slots in order
     */
    public static ArrayList<Integer> cuadroDesdeSiembra(List<Integer> sembrados) {
        int p = siguientePotenciaDeDos(Math.max(2, sembrados.size()));
        ArrayList<Integer> cuadro = new ArrayList<>();
        for (int semilla : ordenSembrado(p)) {
            cuadro.add(semilla <= sembrados.size() ? sembrados.get(semilla - 1) : Fase.LIBRE);
        }
        return cuadro;
    }

    /**
     * Names a knockout round by the number of teams in it, such as {@code Final}.
     *
     * @param equiposEnRonda teams playing the round
     * @return the round name
     */
    public static String nombreRonda(int equiposEnRonda) {
        switch (equiposEnRonda) {
            case 2:
                return "Final";
            case 4:
                return "Semifinales";
            case 8:
                return "Cuartos de final";
            case 16:
                return "Octavos de final";
            case 32:
                return "Dieciseisavos de final";
            default:
                return "Ronda de " + equiposEnRonda;
        }
    }
}
