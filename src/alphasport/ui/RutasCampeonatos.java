package alphasport.ui;

import alphasport.model.Permiso;
import alphasport.model.TipoFormato;
import alphasport.model.Usuario;
import alphasport.service.GestorCampeonatos;
import java.util.List;
import java.util.Map;

/**
 * Routes of the championship list rather than of one championship: list the active ones, choose one, create,
 * finish or take one without organizer, and the history. Ownership is checked by {@link GestorCampeonatos}.
 */
final class RutasCampeonatos implements ModuloRutas {

    private final GestorCampeonatos gestor;
    private final Presentador presentador;

    /**
     * Creates the module.
     *
     * @param gestor      championship manager
     * @param presentador turns results into JSON
     */
    RutasCampeonatos(GestorCampeonatos gestor, Presentador presentador) {
        this.gestor = gestor;
        this.presentador = presentador;
    }

    @Override
    public void registrar(Rutas<Rutas.Consulta> consultas, Rutas<Rutas.Accion> acciones) {
        consultas.con(Permiso.VER, "campeonatos", p -> {
            Usuario u = p.api().getUsuarioActual();
            return Presentador.mapa("ok", true, "campeonatos", lista(gestor.activos(u)), "sinOrganizador", lista(gestor.sinOrganizador(u)),
                    "elegido", p.api().codigoElegido());
        }).con(Permiso.VER, "historial", p -> presentador.historial(gestor.historial(p.api().getUsuarioActual())));
        Permiso gestionar = Permiso.GESTIONAR_CAMPEONATO;
        acciones.con(Permiso.VER, "campeonato/elegir", p -> {
            String codigo = p.texto("codigo");
            // Fails with PERMISO if it belongs to another organizer.
            gestor.paraLeer(codigo, p.api().getUsuarioActual());
            p.api().elegir(codigo);
            return p.listo(null);
        }).con(gestionar, "nuevo", p -> {
            // With "same teams", the teams of the chosen championship are copied; it must be the user's own.
            GestorCampeonatos.Creado creado = gestor.crear(p.api().getUsuarioActual(), p.texto("nombre"), TipoFormato.valueOf(p.texto("formato")),
                    RutasCampeonato.configuracion(p.objeto("config")), p.si("mismosEquipos") ? p.api().codigoElegido() : null);
            p.api().elegir(creado.servicio().getCampeonato().getCodigo());
            // The message lists the promotions and relegations applied, if any.
            return p.listo(creado.movimientos().isEmpty() ? null : creado.movimientos());
        }).con(gestionar, "campeonato/terminar", p -> {
            String codigo = p.tiene("codigo") ? p.texto("codigo") : p.api().codigoElegido();
            gestor.terminar(codigo, p.api().getUsuarioActual());
            p.api().olvidarElegido(codigo);
            return p.listo("El campeonato terminó y quedó en el historial.");
        }).con(gestionar, "campeonato/tomar", p -> {
            String codigo = p.texto("codigo");
            gestor.tomar(codigo, p.api().getUsuarioActual());
            p.api().elegir(codigo);
            return p.listo("Ahora usted organiza este campeonato.");
        }).con(gestionar, "historial/eliminar", p -> {
            gestor.eliminarDelHistorial(p.texto("codigo"), p.api().getUsuarioActual());
            return p.listo(null);
        });
    }

    static List<Object> lista(List<GestorCampeonatos.Resumen> resumenes) {
        return resumenes.stream().map(r -> (Object) resumen(r)).toList();
    }

    static Map<String, Object> resumen(GestorCampeonatos.Resumen r) {
        return Presentador.mapa("codigo", r.codigo(), "nombre", r.nombre(), "formato", r.formato().name(), "formatoNombre", r.formato().getNombre(),
                "estado", r.estado(), "fase", r.fase(), "organizador", r.organizador(), "sinOrganizador", r.propietario() == 0,
                "equipos", r.equipos(), "partidosJugados", r.partidosJugados(), "partidos", r.partidos());
    }
}
