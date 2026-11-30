package alphasport.ui;

import alphasport.model.Permiso;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Route table of the API: each route has the {@link Permiso} it requires and its handler. The {@link ModuloRutas}
 * fill it, so adding a route means adding one line in its module with the permission next to it.
 *
 * @param <A> handler type: {@link Consulta} or {@link Accion}
 */
final class Rutas<A> {

    /** Handles a query (GET), which only reads. */
    @FunctionalInterface
    interface Consulta {

        /**
         * Handles the request.
         *
         * @param p request data
         * @return the JSON response
         */
        Map<String, Object> atender(Peticion p);
    }

    /** Handles an action (POST), which may change data. */
    @FunctionalInterface
    interface Accion {

        /**
         * Handles the request.
         *
         * @param p request data
         * @return the JSON response
         * @throws Exception if a rule or the storage rejects the action
         */
        Map<String, Object> atender(Peticion p) throws Exception;
    }

    /**
     * A registered route.
     *
     * @param <A>       handler type
     * @param permiso   required permission, or {@code null} for a public route without session
     * @param manejador handler
     */
    record Ruta<A>(Permiso permiso, A manejador) {
    }

    /**
     * A route found for a request path.
     *
     * @param <A>   handler type
     * @param ruta  matched route
     * @param resto text after the prefix, such as the id in {@code partido/12}
     */
    record Encontrada<A>(Ruta<A> ruta, String resto) {
    }

    private final Map<String, Ruta<A>> exactas = new LinkedHashMap<>();
    private final Map<String, Ruta<A>> prefijos = new LinkedHashMap<>();

    /**
     * Registers a route that needs no session, such as sign-in, sign-out or the catalog.
     *
     * @param ruta      exact path
     * @param manejador handler
     * @return this table, for chaining
     * @throws IllegalStateException if the path is already registered
     */
    Rutas<A> publica(String ruta, A manejador) {
        return poner(exactas, ruta, new Ruta<>(null, manejador));
    }

    /**
     * Registers a route that requires a permission.
     *
     * @param permiso   required permission
     * @param ruta      exact path
     * @param manejador handler
     * @return this table, for chaining
     * @throws IllegalStateException if the path is already registered
     */
    Rutas<A> con(Permiso permiso, String ruta, A manejador) {
        return poner(exactas, ruta, new Ruta<>(Objects.requireNonNull(permiso, ruta), manejador));
    }

    /**
     * Registers a route followed by data: {@code partido/} handles {@code partido/12} and
     * {@code partido/12/device}.
     *
     * @param permiso   required permission
     * @param prefijo   path prefix
     * @param manejador handler
     * @return this table, for chaining
     * @throws IllegalStateException if the prefix is already registered
     */
    Rutas<A> conPrefijo(Permiso permiso, String prefijo, A manejador) {
        return poner(prefijos, prefijo, new Ruta<>(Objects.requireNonNull(permiso, prefijo), manejador));
    }

    private Rutas<A> poner(Map<String, Ruta<A>> tabla, String ruta, Ruta<A> r) {
        if (exactas.containsKey(ruta) || prefijos.containsKey(ruta)) {
            throw new IllegalStateException("Ruta repetida: " + ruta);
        }
        tabla.put(ruta, r);
        return this;
    }

    /**
     * Finds the route for a path, exact matches first and then prefixes.
     *
     * @param ruta request path
     * @return the route with the remaining text, or empty if none matches
     */
    Optional<Encontrada<A>> buscar(String ruta) {
        Ruta<A> exacta = exactas.get(ruta);
        if (exacta != null) {
            return Optional.of(new Encontrada<>(exacta, ""));
        }
        return prefijos.entrySet().stream().filter(e -> ruta.startsWith(e.getKey())).findFirst()
                .map(e -> new Encontrada<>(e.getValue(), ruta.substring(e.getKey().length())));
    }

    /**
     * Lists the registered routes with their permission, so the tests can check them.
     *
     * @return path to permission, {@code null} for public routes; prefixes end with {@code …}
     */
    Map<String, Permiso> permisos() {
        Map<String, Permiso> todas = new LinkedHashMap<>();
        exactas.forEach((k, v) -> todas.put(k, v.permiso()));
        prefijos.forEach((k, v) -> todas.put(k + "…", v.permiso()));
        return Collections.unmodifiableMap(todas);
    }

    /**
     * Lists the registered route names.
     *
     * @return the route names
     */
    Set<String> nombres() {
        return permisos().keySet();
    }
}
