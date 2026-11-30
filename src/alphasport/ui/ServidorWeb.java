package alphasport.ui;

import alphasport.persistence.PersistenciaException;
import alphasport.service.ReglaNegocioException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Web server of the web version: serves the interface (HTML, CSS, JS) and the JSON API under {@code /api/},
 * delegating every request to an {@link ApiControlador}. Locally it only listens on 127.0.0.1; when published
 * ({@link #iniciarEnInternet}) it only accepts the given public address, such as the Render one.
 * <p>
 * Each browser has its own session: the token travels in the {@value #COOKIE} cookie, HttpOnly so scripts cannot
 * read it and SameSite=Strict so other pages cannot use it. The API also checks that the Host is this server,
 * against DNS rebinding, and that actions (POST) come from this same page.
 */
public class ServidorWeb {

    /** Name of the session cookie. */
    public static final String COOKIE = "alphasport_sesion";
    /** Header with the championship code each request asks for; {@code servicioRemoto.js} sets it. */
    public static final String CABECERA_CAMPEONATO = "X-AlphaSport-Campeonato";

    private static final Map<String, String> TIPOS = Map.of(
            "html", "text/html; charset=utf-8", "css", "text/css; charset=utf-8",
            "js", "text/javascript; charset=utf-8", "json", "application/json; charset=utf-8",
            "png", "image/png", "svg", "image/svg+xml", "ico", "image/x-icon", "webp", "image/webp",
            "jpg", "image/jpeg", "gif", "image/gif");

    private final Path carpetaWeb;
    private final ApiControlador api;
    private HttpServer servidor;
    private int puerto;
    // Public address such as alphasport.onrender.com; null for the local server.
    private String anfitrionPublico;
    // Extra action when the organizer presses "Cerrar programa"; by default only the server stops.
    private Runnable alSalir = () -> {
    };

    /**
     * Creates the server.
     *
     * @param carpetaWeb folder with the web interface
     * @param api        controller that handles the API
     */
    public ServidorWeb(Path carpetaWeb, ApiControlador api) {
        this.carpetaWeb = carpetaWeb.toAbsolutePath().normalize();
        this.api = api;
    }

    /**
     * Sets an extra action to run when the program is closed from the web; {@link AlphaSportApp} ends the process.
     *
     * @param accion action to run
     */
    public void alSalir(Runnable accion) {
        this.alSalir = accion;
    }

    /**
     * Starts the local server on the first free port from {@code puertoInicial}, trying 20 ports.
     *
     * @param puertoInicial first port to try
     * @return the port in use
     * @throws IOException if none of the ports is free
     */
    public int iniciar(int puertoInicial) throws IOException {
        for (int puerto = puertoInicial; puerto < puertoInicial + 20; puerto++) {
            try {
                servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), puerto), 0);
                servidor.createContext("/api/", this::atenderApi);
                servidor.createContext("/", this::atenderArchivo);
                servidor.start();
                this.puerto = puerto;
                return puerto;
            } catch (BindException ocupado) {
                servidor = null;
            }
        }
        throw new IOException("No hay puertos libres entre " + puertoInicial + " y " + (puertoInicial + 19));
    }

    /**
     * Starts the server published on the internet: it listens on every interface of the port and only accepts
     * the public address. The provider puts HTTPS in front, and closing the program from the web is disabled.
     *
     * @param puerto    port given by the provider
     * @param anfitrion public host name
     * @return the port in use
     * @throws IOException if the port cannot be opened
     */
    public int iniciarEnInternet(int puerto, String anfitrion) throws IOException {
        this.anfitrionPublico = anfitrion.toLowerCase();
        servidor = HttpServer.create(new InetSocketAddress(puerto), 0);
        servidor.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(8));
        servidor.createContext("/api/", this::atenderApi);
        servidor.createContext("/", this::atenderArchivo);
        servidor.start();
        this.puerto = puerto;
        return puerto;
    }

    /** Stops the server immediately, if it was started. */
    public void detener() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private void atenderApi(HttpExchange intercambio) throws IOException {
        String ruta = intercambio.getRequestURI().getPath().substring("/api/".length());
        String metodo = intercambio.getRequestMethod();
        String problema = origenInvalido(intercambio);
        if (problema != null) {
            responder(intercambio, 403, Presentador.mapa("ok", false, "codigo", "ORIGEN", "error", problema));
            return;
        }
        // This browser with its cookie session; if it signs in or out, enviar() sends the new cookie.
        String token = tokenDeCookie(intercambio);
        ApiControlador api = this.api.cliente(token, campeonatoPedido(intercambio));
        intercambio.setAttribute(ATRIBUTO_CLIENTE, new Cliente(api, token));
        try {
            // Files: the controller checks the permission and synchronizes, as for the desktop.
            if (metodo.equals("GET") && ruta.equals("respaldo")) {
                descargar(intercambio, api.respaldo());
            } else if (metodo.equals("GET") && ruta.equals("exportar/historial")) {
                descargar(intercambio, api.historialEnTexto());
            } else if (metodo.equals("POST") && ruta.equals("respaldo")) {
                responder(intercambio, 200, api.abrirRespaldo(intercambio.getRequestBody().readAllBytes()));
            } else if (metodo.equals("POST") && ruta.equals("salir")) {
                api.exigirAdministrador();
                if (anfitrionPublico != null) {
                    throw new ReglaNegocioException("En la versión en internet el programa no se cierra.");
                }
                responder(intercambio, 200, Presentador.mapa("ok", true));
                new Thread(() -> {
                    detener();
                    alSalir.run();
                }).start();
            } else if (metodo.equals("GET") && ruta.startsWith("foto/")) {
                // Player ID photo or team crest.
                String nombre = ruta.substring("foto/".length());
                byte[] foto = api.foto(nombre);
                if (foto == null) {
                    enviar(intercambio, 404, "text/plain; charset=utf-8", "No encontrado".getBytes(StandardCharsets.UTF_8));
                } else {
                    // Every new photo gets a new name, so it can be cached safely.
                    intercambio.getResponseHeaders().set("Cache-Control", "private, max-age=86400, immutable");
                    enviar(intercambio, 200, nombre.endsWith(".png") ? "image/png" : "image/jpeg", foto);
                }
            } else if (metodo.equals("GET") && ruta.startsWith("imagen/")) {
                // News photo: only of published news, or of any news for the organizer.
                String nombre = ruta.substring("imagen/".length());
                byte[] foto = api.imagenNoticia(nombre);
                if (foto == null) {
                    enviar(intercambio, 404, "text/plain; charset=utf-8", "No encontrado".getBytes(StandardCharsets.UTF_8));
                } else {
                    String extension = nombre.substring(nombre.lastIndexOf('.') + 1).toLowerCase();
                    intercambio.getResponseHeaders().set("Cache-Control", "private, max-age=3600");
                    enviar(intercambio, 200, TIPOS.getOrDefault(extension, "application/octet-stream"), foto);
                }
            } else if (metodo.equals("GET")) {
                responder(intercambio, 200, api.consultar(ruta));
            } else {
                String cuerpo = new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                responder(intercambio, 200, api.ejecutar(ruta, Json.leerObjeto(cuerpo)));
            }
        } catch (ReglaNegocioException e) {
            responder(intercambio, 200, Presentador.mapa("ok", false, "codigo", e.getCodigo(), "error", e.getMessage()));
        } catch (PersistenciaException e) {
            responder(intercambio, 500, Presentador.mapa("ok", false, "codigo", "ARCHIVO", "error", e.getMessage()));
        } catch (Exception e) {
            // The technical detail stays in the console; the user gets a plain message.
            e.printStackTrace();
            responder(intercambio, 500, Presentador.mapa("ok", false, "codigo", "ERROR",
                    "error", MensajeUsuario.INESPERADO));
        }
    }

    private void atenderArchivo(HttpExchange intercambio) throws IOException {
        String ruta = intercambio.getRequestURI().getPath();
        Path archivo = carpetaWeb.resolve(ruta.equals("/") ? "index.html" : ruta.substring(1)).normalize();
        if (!archivo.startsWith(carpetaWeb) || !Files.isRegularFile(archivo)) {
            enviar(intercambio, 404, "text/plain; charset=utf-8", "No encontrado".getBytes(StandardCharsets.UTF_8));
            return;
        }
        String nombre = archivo.getFileName().toString();
        String extension = nombre.substring(nombre.lastIndexOf('.') + 1).toLowerCase();
        intercambio.getResponseHeaders().set("Cache-Control", "no-store");
        enviar(intercambio, 200, TIPOS.getOrDefault(extension, "application/octet-stream"), Files.readAllBytes(archivo));
    }

    private static final String ATRIBUTO_CLIENTE = "alphasport.cliente";

    private record Cliente(ApiControlador api, String tokenRecibido) {
    }

    /**
     * Reads the championship code requested in the {@value #CABECERA_CAMPEONATO} header. Asking for one grants no
     * permission: the manager checks whether the user may see or change it.
     *
     * @param intercambio HTTP exchange
     * @return the code, or {@code null} if missing or not shaped like a code
     */
    static String campeonatoPedido(HttpExchange intercambio) {
        String codigo = intercambio.getRequestHeaders().getFirst(CABECERA_CAMPEONATO);
        return codigo != null && codigo.matches("[A-Za-z0-9-]{1,40}") ? codigo : null;
    }

    /**
     * Reads the session token from the cookie.
     *
     * @param intercambio HTTP exchange
     * @return the token, or {@code null} if the cookie is missing
     */
    static String tokenDeCookie(HttpExchange intercambio) {
        for (String cabecera : intercambio.getRequestHeaders().getOrDefault("Cookie", List.of())) {
            for (String parte : cabecera.split(";")) {
                String[] par = parte.trim().split("=", 2);
                if (par.length == 2 && par[0].equals(COOKIE) && !par[1].isBlank()) {
                    return par[1].trim();
                }
            }
        }
        return null;
    }

    /**
     * Builds the {@code Set-Cookie} value that stores the token, or deletes the cookie.
     *
     * @param token session token, or {@code null} to delete it
     * @return the cookie value
     */
    static String cookie(String token) {
        return COOKIE + "=" + (token == null ? "; Max-Age=0" : token) + "; Path=/; HttpOnly; SameSite=Strict";
    }

    /** Adds {@code Secure} on the internet so the cookie only travels over HTTPS. */
    private String cookieDe(String token) {
        return anfitrionPublico == null ? cookie(token) : cookie(token) + "; Secure";
    }

    private Set<String> anfitriones() {
        return anfitrionPublico != null ? Set.of(anfitrionPublico)
                : Set.of("127.0.0.1:" + puerto, "localhost:" + puerto, "[::1]:" + puerto);
    }

    /**
     * Returns why a request is rejected, or {@code null} if it can be served. The Host must be this server and,
     * for actions, the Origin (or Referer) must be this same page, so another page open in the browser cannot
     * send actions with the organizer's session.
     */
    private String origenInvalido(HttpExchange intercambio) {
        String host = intercambio.getRequestHeaders().getFirst("Host");
        if (host == null || !anfitriones().contains(host.toLowerCase())) {
            return anfitrionPublico != null ? "Abra AlphaSport con su dirección: https://" + anfitrionPublico
                    : "Abra AlphaSport con la dirección que muestra el programa (http://127.0.0.1:" + puerto + ").";
        }
        if (intercambio.getRequestMethod().equals("GET")) {
            return null;
        }
        String origen = intercambio.getRequestHeaders().getFirst("Origin");
        if (origen == null) {
            String referer = intercambio.getRequestHeaders().getFirst("Referer");
            origen = referer == null ? null : referer.replaceFirst("^(https?://[^/]+).*$", "$1");
        }
        if (origen == null || !anfitriones().contains(origen.toLowerCase().replaceFirst(anfitrionPublico != null ? "^https?://" : "^http://", ""))) {
            return "Acción rechazada: no viene de la página de AlphaSport.";
        }
        return null;
    }

    private void responder(HttpExchange intercambio, int codigo, Map<String, Object> datos) throws IOException {
        enviar(intercambio, codigo, TIPOS.get("json"), Json.escribir(datos).getBytes(StandardCharsets.UTF_8));
    }

    private void descargar(HttpExchange intercambio, ApiControlador.Descarga descarga) throws IOException {
        intercambio.getResponseHeaders().set("Content-Disposition",
                "attachment; filename*=UTF-8''" + URLEncoder.encode(descarga.nombre(), StandardCharsets.UTF_8).replace("+", "%20"));
        enviar(intercambio, 200, descarga.tipo(), descarga.datos());
    }

    private void enviar(HttpExchange intercambio, int codigo, String tipo, byte[] datos) throws IOException {
        if (intercambio.getAttribute(ATRIBUTO_CLIENTE) instanceof Cliente c && !Objects.equals(c.api().getToken(), c.tokenRecibido())) {
            // The client signed in, changed user or signed out.
            intercambio.getResponseHeaders().set("Set-Cookie", cookieDe(c.api().getToken()));
        }
        intercambio.getResponseHeaders().set("Content-Type", tipo);
        intercambio.sendResponseHeaders(codigo, datos.length);
        try (OutputStream salida = intercambio.getResponseBody()) {
            salida.write(datos);
        }
    }
}
