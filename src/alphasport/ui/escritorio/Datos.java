package alphasport.ui.escritorio;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Helpers to read the JSON maps and lists that {@link alphasport.ui.Presentador} returns, with safe defaults for
 * missing values.
 */
final class Datos {

    /**
     * On-screen squad order for players as maps, including unsaved ones: goalkeeper, defense, midfield and attack,
     * then shirt number and name. The rule is that of {@link alphasport.model.Jugador#POR_LINEA}.
     */
    static final java.util.Comparator<Map<String, Object>> POR_LINEA = java.util.Comparator
            .comparingInt((Map<String, Object> j) -> alphasport.model.Jugador.lineaDe(s(j, "posicion")))
            .thenComparingInt(j -> n(j, "dorsal"))
            .thenComparing(j -> s(j, "nombre"), String.CASE_INSENSITIVE_ORDER);

    private Datos() {
    }

    /**
     * Reads a value as text.
     *
     * @param m     map, or {@code null}
     * @param clave key
     * @return the text, or {@code ""} if missing
     */
    static String s(Map<String, Object> m, String clave) {
        Object v = m == null ? null : m.get(clave);
        return v == null ? "" : v.toString();
    }

    /**
     * Reads a value as a whole number.
     *
     * @param m     map, or {@code null}
     * @param clave key
     * @return the number, or {@code 0} if missing or not a number
     */
    static int n(Map<String, Object> m, String clave) {
        Object v = m == null ? null : m.get(clave);
        return v instanceof Number numero ? numero.intValue() : 0;
    }

    /**
     * Reads a value as a flag.
     *
     * @param m     map, or {@code null}
     * @param clave key
     * @return {@code true} only if the value is {@code true}
     */
    static boolean b(Map<String, Object> m, String clave) {
        return m != null && Boolean.TRUE.equals(m.get(clave));
    }

    /**
     * Reads a nested map.
     *
     * @param m     map, or {@code null}
     * @param clave key
     * @return the map, or {@code null} if missing
     */
    @SuppressWarnings("unchecked")
    static Map<String, Object> m(Map<String, Object> m, String clave) {
        Object v = m == null ? null : m.get(clave);
        return v instanceof Map ? (Map<String, Object>) v : null;
    }

    /**
     * Reads a list of maps.
     *
     * @param m     map, or {@code null}
     * @param clave key
     * @return the list, or an empty one if missing
     */
    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> l(Map<String, Object> m, String clave) {
        Object v = m == null ? null : m.get(clave);
        return v instanceof List ? (List<Map<String, Object>>) v : new ArrayList<>();
    }

    /**
     * Reads a list of plain values.
     *
     * @param m     map, or {@code null}
     * @param clave key
     * @return the list, or an empty one if missing
     */
    @SuppressWarnings("unchecked")
    static List<Object> lista(Map<String, Object> m, String clave) {
        Object v = m == null ? null : m.get(clave);
        return v instanceof List ? (List<Object>) v : new ArrayList<>();
    }

    /**
     * Builds an ordered map from alternating keys and values.
     *
     * @param pares keys (texts) and values, alternating
     * @return the map
     */
    static Map<String, Object> mapa(Object... pares) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            m.put((String) pares[i], pares[i + 1]);
        }
        return m;
    }

    /**
     * Formats a match date as {@code dd/mm/yyyy}, followed by the time when there is one.
     *
     * @param p match as JSON
     * @return the date text, or {@code Por definir}
     */
    static String fecha(Map<String, Object> p) {
        String f = s(p, "fecha");
        String texto = f.matches("\\d{4}-\\d{2}-\\d{2}") ? f.substring(8) + "/" + f.substring(5, 7) + "/" + f.substring(0, 4)
                : (f.isEmpty() ? "Por definir" : f);
        return s(p, "hora").isEmpty() ? texto : texto + " · " + s(p, "hora");
    }
}
