package alphasport.ui.escritorio;

import static alphasport.ui.escritorio.Datos.b;
import static alphasport.ui.escritorio.Datos.m;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

/**
 * [REQ-07] Vote timing texts shared by the screens, such as «quedan 23 h 5 min» and «23/11 a las 18:00».
 */
final class TiempoVotacion {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("dd/MM 'a las' HH:mm", Locale.forLanguageTag("es"));

    private TiempoVotacion() {
    }

    /**
     * Reads the vote closing time from the JSON.
     *
     * @param votacion vote as JSON, or {@code null}
     * @return the time in ms, or {@code 0} if it has none
     */
    static long cierraEn(Map<String, Object> votacion) {
        Object v = votacion == null ? null : votacion.get("cierraEn");
        return v instanceof Number x ? x.longValue() : 0;
    }

    /**
     * Formats a time as «23/11 a las 18:00».
     *
     * @param ms time in milliseconds since 1970
     * @return the text, or {@code ""} for {@code 0}
     */
    static String hora(long ms) {
        return ms <= 0 ? "" : HORA.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()));
    }

    /**
     * Describes the time left: «quedan 2 d 3 h», «quedan 23 h 5 min» or «quedan 8 min».
     *
     * @param cierraEn closing time in ms
     * @return the remaining-time text
     */
    static String restante(long cierraEn) {
        long minutos = Math.max(0, (cierraEn - System.currentTimeMillis() + 59_999) / 60_000);
        long horas = minutos / 60, dias = horas / 24;
        if (dias > 1) {
            return "quedan " + dias + " d " + (horas % 24) + " h";
        }
        if (horas > 0) {
            return "quedan " + horas + " h " + (minutos % 60) + " min";
        }
        return minutos == 1 ? "queda 1 min" : "quedan " + minutos + " min";
    }

    /**
     * Tells whether the public can vote on the match now.
     *
     * @param partido match as JSON
     * @return {@code true} if the vote is open
     */
    static boolean abierta(Map<String, Object> partido) {
        return b(m(partido, "votacion"), "abierta");
    }

    /**
     * Tells whether the match was a walkover, which is not played and has no vote.
     *
     * @param partido match as JSON
     * @return {@code true} for a walkover
     */
    static boolean esWalkover(Map<String, Object> partido) {
        return b(partido, "walkover");
    }
}
