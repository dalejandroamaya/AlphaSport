package alphasport.ui;

import alphasport.model.Permiso;
import alphasport.service.PerfilService;
import alphasport.service.SesionService;
import java.util.Map;

/**
 * «Mi perfil» routes for organizers and fans: view and edit data, change the password and verify the email
 * through {@link PerfilService}. The account always comes from the session; a {@code usuario} field in the body
 * is ignored.
 */
final class RutasPerfil implements ModuloRutas {

    private final SesionService sesion;

    /**
     * Creates the module.
     *
     * @param sesion session service that provides the profile service
     */
    RutasPerfil(SesionService sesion) {
        this.sesion = sesion;
    }

    @Override
    public void registrar(Rutas<Rutas.Consulta> consultas, Rutas<Rutas.Accion> acciones) {
        PerfilService perfil = sesion.perfil();
        consultas.con(Permiso.VER, "perfil", p -> {
            try {
                return Presentador.mapa("ok", true, "perfil", perfil.ver(usuario(p)));
            } catch (alphasport.persistence.PersistenciaException e) {
                throw new IllegalStateException(e.getMessage(), e);
            }
        });
        acciones.con(Permiso.VER, "perfil/datos", p -> {
            String mensaje = perfil.actualizarDatos(usuario(p), p.texto("nombre"), p.texto("correo"), p.texto("claveActual"));
            return respuesta(perfil, p, mensaje);
        }).con(Permiso.VER, "perfil/clave", p -> {
            perfil.cambiarClave(usuario(p), p.texto("claveActual"), p.texto("clave"), p.texto("confirmacion"));
            return respuesta(perfil, p, "Contraseña cambiada.");
        }).con(Permiso.VER, "perfil/codigo", p -> respuesta(perfil, p, perfil.enviarCodigo(usuario(p))))
          .con(Permiso.VER, "perfil/verificar", p -> {
              perfil.verificarCodigo(usuario(p), p.texto("codigo"));
              return respuesta(perfil, p, "¡Correo verificado!");
          });
    }

    private static String usuario(Peticion p) {
        return p.api().getUsuarioActual().getNombre();
    }

    private static Map<String, Object> respuesta(PerfilService perfil, Peticion p, String mensaje) throws Exception {
        return Presentador.mapa("ok", true, "mensaje", mensaje, "perfil", perfil.ver(usuario(p)));
    }
}
