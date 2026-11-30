package alphasport.ui;

import alphasport.service.ReglaNegocioException;
import java.util.List;
import java.util.Map;

/**
 * What a route handler receives: the requesting client with its session, the text after the route prefix and the
 * JSON body, plus helpers to read the JSON without repeating conversions in every module.
 *
 * @param api    controller of the requesting client
 * @param resto  text after the route prefix
 * @param cuerpo JSON body
 */
record Peticion(ApiControlador api, String resto, Map<String, Object> cuerpo) {

    /**
     * Builds the normal response of an action: the message, the updated state and the session.
     *
     * @param mensaje message for the user, or {@code null}
     * @return the JSON response
     */
    Map<String, Object> listo(String mensaje) {
        return api.respuesta(mensaje);
    }

    /**
     * Reads a text field of the body.
     *
     * @param clave field name
     * @return the text, or {@code ""} if missing
     */
    String texto(String clave) {
        return texto(cuerpo, clave);
    }

    /**
     * Reads an integer field of the body.
     *
     * @param clave field name
     * @return the integer
     * @throws ReglaNegocioException if the value is not a number
     */
    int entero(String clave) {
        return entero(cuerpo.get(clave));
    }

    /**
     * Reads a boolean field of the body.
     *
     * @param clave field name
     * @return {@code true} only if the value is {@code true}
     */
    boolean si(String clave) {
        return Boolean.TRUE.equals(cuerpo.get(clave));
    }

    /**
     * Tells whether the body has a field.
     *
     * @param clave field name
     * @return {@code true} if present, even with a {@code null} value
     */
    boolean tiene(String clave) {
        return cuerpo.containsKey(clave);
    }

    /**
     * Reads a list field of the body.
     *
     * @param clave field name
     * @return the list, or an empty list if missing
     */
    List<Object> lista(String clave) {
        return lista(cuerpo, clave);
    }

    /**
     * Reads an object field of the body.
     *
     * @param clave field name
     * @return the object, or {@code null} if missing
     */
    Map<String, Object> objeto(String clave) {
        return objeto(cuerpo, clave);
    }

    /**
     * Reads a text field of a JSON object.
     *
     * @param m     JSON object
     * @param clave field name
     * @return the text, or {@code ""} if missing
     */
    static String texto(Map<String, Object> m, String clave) {
        Object v = m.get(clave);
        return v == null ? "" : v.toString();
    }

    /**
     * Converts a JSON value into an integer.
     *
     * @param v number or numeric text
     * @return the integer
     * @throws ReglaNegocioException if the value is not a number
     */
    static int entero(Object v) {
        if (v instanceof Number n) {
            return n.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(v).trim());
        } catch (NumberFormatException e) {
            throw new ReglaNegocioException("Valor numérico inválido: " + v);
        }
    }

    /**
     * Casts a JSON value to an object.
     *
     * @param o JSON object value
     * @return the same value as a map
     */
    @SuppressWarnings("unchecked")
    static Map<String, Object> mapa(Object o) {
        return (Map<String, Object>) o;
    }

    /**
     * Reads an object field of a JSON object.
     *
     * @param m     JSON object
     * @param clave field name
     * @return the object, or {@code null} if missing
     */
    static Map<String, Object> objeto(Map<String, Object> m, String clave) {
        Object v = m.get(clave);
        return v == null ? null : mapa(v);
    }

    /**
     * Reads a list field of a JSON object.
     *
     * @param m     JSON object
     * @param clave field name
     * @return the list, or an empty list if missing
     */
    @SuppressWarnings("unchecked")
    static List<Object> lista(Map<String, Object> m, String clave) {
        Object v = m.get(clave);
        return v == null ? List.of() : (List<Object>) v;
    }
}
