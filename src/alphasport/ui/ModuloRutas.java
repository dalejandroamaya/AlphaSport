package alphasport.ui;

/**
 * API module (session, championship, teams, matches, voting, news, profile) that registers its queries and actions
 * in {@link Rutas}, each with its permission. A new module is a new class that leaves the others untouched.
 */
interface ModuloRutas {

    /**
     * Registers the module's routes.
     *
     * @param consultas read-only routes (GET)
     * @param acciones  routes that may change data (POST)
     */
    void registrar(Rutas<Rutas.Consulta> consultas, Rutas<Rutas.Accion> acciones);
}
