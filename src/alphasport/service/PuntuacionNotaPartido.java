package alphasport.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;

/**
 * [REQ-07] {@link ReglaPuntuacion} for the system rating of a match on a 1.0 to 10.0 scale: 6.0 base for everyone
 * who played; goal +1.0, assist +0.5, yellow card -0.5, red card -2.0. A goalkeeper also gets +1.5 for a clean
 * sheet or -0.3 per goal conceded. The result is clamped to 1.0..10.0 and rounded to one decimal. The web
 * version mirrors it in {@code web/js/service/calificaciones.js}.
 */
public final class PuntuacionNotaPartido implements ReglaPuntuacion {

    /** Shared instance of these rules. */
    public static final PuntuacionNotaPartido REGLAS = new PuntuacionNotaPartido();

    /** Base rating for every player who played. */
    public static final double NOTA_BASE = 6.0;
    /** Points per goal. */
    public static final double PUNTOS_GOL = 1.0;
    /** Points per assist. */
    public static final double PUNTOS_ASISTENCIA = 0.5;
    /** Points per yellow card. */
    public static final double PUNTOS_AMARILLA = -0.5;
    /** Points per red card. */
    public static final double PUNTOS_ROJA = -2.0;
    /** Goalkeeper points for a clean sheet. */
    public static final double PUNTOS_VALLA_INVICTA = 1.5;
    /** Goalkeeper points per goal conceded. */
    public static final double PUNTOS_GOL_RECIBIDO = -0.3;
    /** Lowest possible rating. */
    public static final double NOTA_MINIMA = 1.0;
    /** Highest possible rating. */
    public static final double NOTA_MAXIMA = 10.0;

    private PuntuacionNotaPartido() {
    }

    @Override
    public double puntuar(DesempenoJugador d, List<String> desglose) {
        double nota = NOTA_BASE;
        desglose.add("Base por jugar: " + texto(NOTA_BASE));
        nota += sumar(desglose, "Gol", d.goles(), PUNTOS_GOL);
        nota += sumar(desglose, "Asistencia", d.asistencias(), PUNTOS_ASISTENCIA);
        nota += sumar(desglose, "Tarjeta amarilla", d.amarillas(), PUNTOS_AMARILLA);
        nota += sumar(desglose, "Tarjeta roja", d.rojas(), PUNTOS_ROJA);
        if (d.portero()) {
            if (d.golesRecibidos() == 0) {
                nota += PUNTOS_VALLA_INVICTA;
                desglose.add("Valla invicta: " + conSigno(PUNTOS_VALLA_INVICTA));
            } else {
                nota += sumar(desglose, "Gol recibido", d.golesRecibidos(), PUNTOS_GOL_RECIBIDO);
            }
        }
        double acotada = Math.max(NOTA_MINIMA, Math.min(NOTA_MAXIMA, nota));
        if (acotada != nota) {
            desglose.add(acotada == NOTA_MAXIMA ? "Ajustada al máximo: " + texto(NOTA_MAXIMA) : "Ajustada al mínimo: " + texto(NOTA_MINIMA));
        }
        return redondear(acotada);
    }

    /**
     * Adds one breakdown line for a concept, such as {@code Gol ×2: +2.0}; other scoring rules can reuse it.
     *
     * @param desglose list that receives the line
     * @param concepto name of the concept
     * @param veces    times it happened; nothing is added if zero or less
     * @param puntos   points per occurrence
     * @return the total points of the concept
     */
    public static double sumar(List<String> desglose, String concepto, int veces, double puntos) {
        if (veces <= 0) {
            return 0;
        }
        double total = veces * puntos;
        desglose.add(concepto + (veces > 1 ? " ×" + veces : "") + ": " + conSigno(total));
        return total;
    }

    /**
     * Rounds to one decimal, half up ({@code 8.45} becomes {@code 8.5}), without floating-point errors.
     *
     * @param valor value to round
     * @return the rounded value
     */
    public static double redondear(double valor) {
        return BigDecimal.valueOf(valor).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private static String texto(double valor) {
        return String.format(Locale.ROOT, "%.1f", redondear(valor));
    }

    private static String conSigno(double valor) {
        return (valor >= 0 ? "+" : "−") + texto(Math.abs(valor));
    }
}
