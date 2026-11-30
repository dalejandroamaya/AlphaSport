package alphasport.ui;

import alphasport.service.AutenticacionService;
import alphasport.service.SesionService;

/** Public session routes of the API: sign up, sign in, sign out and ask who is signed in, through {@link SesionService}. */
final class RutasSesion implements ModuloRutas {

    private final SesionService sesion;

    /**
     * Creates the module.
     *
     * @param sesion session service
     */
    RutasSesion(SesionService sesion) {
        this.sesion = sesion;
    }

    @Override
    public void registrar(Rutas<Rutas.Consulta> consultas, Rutas<Rutas.Accion> acciones) {
        consultas.publica("sesion", p -> Presentador.mapa("ok", true, "sesion", p.api().sesion()));
        acciones.publica("login", p -> {
            p.api().entrar(sesion.iniciar(p.texto("usuario"), p.texto("clave")));
            return p.listo(null);
        }).publica("registro", p -> {
            // The account type is passed as sent; the service only accepts ORGANIZADOR or AFICIONADO.
            p.api().entrar(sesion.registrar(new AutenticacionService.SolicitudRegistro(p.texto("usuario"), p.texto("nombre"),
                    p.texto("correo"), p.texto("clave"), p.texto("confirmacion"), p.texto("tipo"))));
            return p.listo("Cuenta creada. ¡Le damos la bienvenida a AlphaSport!");
        }).publica("logout", p -> {
            p.api().salir();
            return Presentador.mapa("ok", true);
        });
    }
}
