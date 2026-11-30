package alphasport.ui.escritorio;

import static alphasport.ui.escritorio.Datos.b;
import static alphasport.ui.escritorio.Datos.l;
import static alphasport.ui.escritorio.Datos.m;
import static alphasport.ui.escritorio.Datos.mapa;
import static alphasport.ui.escritorio.Datos.n;
import static alphasport.ui.escritorio.Datos.s;

import alphasport.model.Usuario;
import alphasport.service.ReglaNegocioException;
import alphasport.ui.ApiControlador;
import alphasport.ui.FabricaAplicacion;
import java.io.File;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.RotateTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.TranslateTransition;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.layout.Pane;
import javafx.scene.text.Font;
import javafx.application.Application;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Desktop version (JavaFX): the same interface and rules as the web, talking to the service layer through
 * {@link alphasport.ui.ApiControlador} without a server. It builds the sign-in screen and the main window, and
 * opens {@link Dialogos} and the views ({@link VistaVotaciones}, {@link VistaDetallePartido}).
 */
public class Aplicacion extends Application {

    /** Keys of the sidebar views, in menu order. */
    static final String[] VISTAS = {"campeonatos", "equipos", "partidos", "votaciones", "posiciones", "llaves", "sanciones", "noticias", "reglas", "perfil"};
    /**
     * Views the fan does not see, since they are for management. Both roles see «Campeonatos»: the organizer
     * manages theirs and the fan picks which one to follow.
     */
    static final java.util.Set<String> VISTAS_SOLO_ADMIN = java.util.Set.of("equipos", "reglas");
    /** Views only the fan sees: the organizer does not vote [REQ-07]. */
    static final java.util.Set<String> VISTAS_SOLO_VISITANTE = java.util.Set.of("votaciones");
    /** View the fan starts on. */
    static final String VISTA_INICIAL_VISITANTE = "partidos";
    /** Display names of {@link #VISTAS}, in the same order. */
    static final String[] NOMBRES_VISTAS = {"Mis campeonatos", "Equipos", "Partidos", "Votaciones", "Posiciones", "Llaves", "Estadísticas", "Noticias", "Reglas", "Mi perfil"};
    /** SVG icon paths of {@link #VISTAS}, in the same order. */
    static final String[] ICONOS_VISTAS = {
        "M8 4h8v5a4 4 0 0 1-8 0V4ZM8 6H5a3 3 0 0 0 3 4M16 6h3a3 3 0 0 1-3 4M12 13v4M9 17h6v4H9z",
        "M12 2 4 5v6c0 5 3.4 9.4 8 11 4.6-1.6 8-6 8-11V5l-8-3Z",
        "M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2ZM3 10h18M8 3v4M16 3v4",
        "M12 3l2.7 5.8 6.3.8-4.6 4.3 1.2 6.2L12 17l-5.6 3.1 1.2-6.2L3 9.6l6.3-.8Z",
        "M4 20V10M10 20V4M16 20v-7M22 20H2",
        "M3 4h5v6H3M3 14h5v6H3M8 7h4v10H8M12 12h5M17 9h4v6h-4",
        "M6.5 4h6a1.5 1.5 0 0 1 1.5 1.5v10a1.5 1.5 0 0 1-1.5 1.5h-6A1.5 1.5 0 0 1 5 15.5v-10A1.5 1.5 0 0 1 6.5 4ZM15 7h3a1.5 1.5 0 0 1 1.5 1.5v10a1.5 1.5 0 0 1-1.5 1.5h-6a1.5 1.5 0 0 1-1.5-1.5V18",
        "M4 5h13v14H6a2 2 0 0 1-2-2V5ZM17 9h3v8a2 2 0 0 1-2 2M7 9h7M7 13h7M7 16h4",
        "M6 3h9l4 4v14H6zM15 3v4h4M9 12h7M9 16h7",
        "M12 4a4 4 0 1 1 0 8a4 4 0 0 1 0-8ZM4 21a8 8 0 0 1 16 0"};
    // Stroke icons (24x24) instead of emojis.
    static final String ICONO_TROFEO = "M8 4h8v5a4 4 0 0 1-8 0V4ZM8 6H5a3 3 0 0 0 3 4M16 6h3a3 3 0 0 1-3 4M12 13v4M9 17h6v4H9z";
    static final String ICONO_LUNA = "M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8Z";
    static final String ICONO_SOL = "M12 7.8a4.2 4.2 0 1 0 0 8.4a4.2 4.2 0 1 0 0-8.4ZM12 2.5v2.2M12 19.3v2.2M2.5 12h2.2M19.3 12h2.2"
            + "M5.3 5.3l1.6 1.6M17.1 17.1l1.6 1.6M5.3 18.7l1.6-1.6M17.1 6.9l1.6-1.6";
    static final String ICONO_MENU = "M4 7h16M4 12h16M4 17h16";
    static final String ICONO_PERSONA = "M12 4a4 4 0 1 1 0 8a4 4 0 1 1 0-8ZM4 21c0-4 4-6 8-6s8 2 8 6";
    static final String ICONO_SALE = "M17 4v14M13 14l4 4 4-4";
    static final String ICONO_ENTRA = "M7 20V6M3 10l4-4 4 4";
    static final String ICONO_DADO = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18ZM12 7l3.5 2.6-1.3 4.1H9.8L8.5 9.6Z";
    static final String ICONO_ESTADIO = "M3 10c0-2 4-4 9-4s9 2 9 4v7c0 2-4 4-9 4s-9-2-9-4zM3 10c0 2 4 4 9 4s9-2 9-4";

    // Builds the connection, services and controller; closed on exit.
    private final FabricaAplicacion fabrica = new FabricaAplicacion();
    Stage stage;
    ApiControlador api;
    Map<String, Object> catalogo;
    Map<String, Object> E = mapa("hay", false);
    Dialogos dialogos;
    boolean claro;

    private Scene scene;
    private String vista = "equipos";
    private final StackPane contenido = new StackPane();
    private final Label titulo = new Label();
    private final Label chipFormato = new Label();
    private final Label chipEquipos = new Label();
    private final Label estado = new Label();
    private final Label chipEstado = new Label();
    private final Button btnCampeon = new Button("Ver campeón");
    // Header selector of the championship the organizer manages, shown only with two or more.
    private final ComboBox<String> selector = new ComboBox<>();
    private final HBox filaSelector = new HBox(8);
    // Code of each selector option, in the same order.
    private List<String> codigosSelector = List.of();
    // True while the options are filled in; changing them then is not choosing another championship.
    private boolean llenandoSelector;
    private HBox cabeceraTorneo;
    private String vistaAnimada = "";
    private Region fotoFondo;
    private final Button btnAvanzar = new Button();
    private final MenuItem itemSiguiente = new MenuItem("Siguiente torneo corto (Clausura)…");
    // File menu options that depend on the championship (see actualizarMenuArchivo).
    private final MenuItem itemCambiar = new MenuItem("Cambiar formato del campeonato…"), itemTerminar = new MenuItem("Terminar campeonato…"),
            itemEliminar = new MenuItem("Eliminar campeonato…"), itemRespaldo = new MenuItem("Guardar copia de seguridad"),
            itemExportar = new MenuItem("Exportar historial (.txt)");
    private final Map<String, ToggleButton> navegacion = new LinkedHashMap<>();
    private final Label toast = new Label();
    private SequentialTransition animacionToast;
    private int filtroFase = -1;
    private String filtroEstado = "todos";
    private int filtroEquipo = -1;
    private int tablaElegida;
    private String filtroSanciones = "todas";
    // Tab chosen in Estadísticas, kept across redraws.
    private int pestanaEstadisticas;
    // «pendientes» or «publicadas» (null = chosen on entry).
    private String pestanaNoticias;
    // «previa» or «resultados» in Gestionar partidos.
    private String pestanaPartidos = "previa";
    // [REQ-07] Remembers unsent scores.
    private VistaVotaciones votaciones = new VistaVotaciones(this);

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        try {
            api = fabrica.controlador();
        } catch (alphasport.persistence.PersistenciaException e) {
            avisarSinDatos(e);
            return;
        }
        // A connection lost mid-query is reported instead of failing silently.
        Thread.currentThread().setUncaughtExceptionHandler((hilo, e) -> {
            if (e instanceof ReglaNegocioException) {
                aviso(e.getMessage());
            } else {
                e.printStackTrace();
            }
        });
        catalogo = api.consultar("catalogo");
        dialogos = new Dialogos(this);
        // DEMO MODE: the email verification code is shown in a window as well as on the console.
        alphasport.service.EnviadorCorreoDemostracion.alEnviar((correo, codigo) -> javafx.application.Platform.runLater(() ->
                dialogos.mensaje("Código de verificación (modo demostración)", "No se envió un correo real. El código para "
                        + correo + " es: " + codigo + ". Vence en 15 minutos y tiene 5 intentos.")));
        Fotos.usar(this);
        cargarFuentes();
        scene = new Scene(new StackPane(), 1280, 820);
        scene.getStylesheets().add(hojaEstilos());
        stage.setTitle("AlphaSport · Gestor de campeonatos");
        stage.getIcons().add(imagen("logo.png"));
        stage.setMinWidth(980);
        stage.setMinHeight(640);
        stage.setScene(scene);
        mostrarLogin();
        stage.setMaximized(true);
        stage.show();
    }

    @Override
    public void stop() {
        fabrica.close();
    }

    /** Explains what to check when the data cannot be opened, since the main window cannot open without it. */
    private static void avisarSinDatos(Exception e) {
        javafx.scene.control.Alert alerta = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.ERROR, e.getMessage());
        alerta.setTitle("AlphaSport");
        alerta.setHeaderText("No se pudieron abrir los datos");
        alerta.getDialogPane().setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        alerta.showAndWait();
        javafx.application.Platform.exit();
    }

    /**
     * Returns the desktop style sheet, from the classpath or from the source folder.
     *
     * @return the style sheet URL
     */
    String hojaEstilos() {
        URL recurso = getClass().getResource("escritorio.css");
        return recurso != null ? recurso.toExternalForm()
                : Path.of("src/alphasport/ui/escritorio/escritorio.css").toUri().toString();
    }

    /**
     * Loads an image from {@code web/img} in the background.
     *
     * @param nombre file name
     * @return the image
     */
    static Image imagen(String nombre) {
        return new Image(FabricaAplicacion.CARPETA_WEB.resolve("img").resolve(nombre).toUri().toString(), true);
    }

    /** Loads Inter (regular, semibold and bold), the web's font, from {@code web/fuentes}. */
    private static void cargarFuentes() {
        Path carpeta = FabricaAplicacion.CARPETA_WEB.resolve("fuentes");
        if (!Files.isDirectory(carpeta)) {
            return;
        }
        try (var archivos = Files.list(carpeta)) {
            archivos.filter(p -> p.toString().endsWith(".ttf")).forEach(p -> Font.loadFont(p.toUri().toString(), 14));
        } catch (Exception e) {
            // Without the bundled fonts, the CSS falls back to Segoe UI.
        }
    }

    /**
     * Builds the «ALPHASPORT SOFTWARE» logo text. On the sign-in screen it follows the theme (navy in light mode,
     * light in dark mode); in the sidebar it is always navy, since the panel is white or grey.
     *
     * @param ancho     width in pixels
     * @param segunModo whether the color follows the theme
     * @return the logo text node
     */
    Node textoMarca(double ancho, boolean segunModo) {
        ImageView marino = new ImageView(imagen("logo-texto.png"));
        marino.setFitWidth(ancho);
        marino.setPreserveRatio(true);
        marino.setSmooth(true);
        if (!segunModo) {
            return marino;
        }
        marino.getStyleClass().add("texto-modo-claro");
        ImageView claroTexto = new ImageView(imagen("logo-texto-claro.png"));
        claroTexto.setFitWidth(ancho);
        claroTexto.setPreserveRatio(true);
        claroTexto.setSmooth(true);
        claroTexto.getStyleClass().add("texto-modo-oscuro");
        return new StackPane(marino, claroTexto);
    }

    /**
     * Builds a stroke icon.
     *
     * @param trazo  SVG path
     * @param clases extra style classes
     * @return the icon
     */
    static SVGPath icono(String trazo, String... clases) {
        SVGPath s = new SVGPath();
        s.setContent(trazo);
        s.getStyleClass().add("icono");
        s.getStyleClass().addAll(clases);
        return s;
    }

    /*
     * Backdrop shared by every screen: the stadium photo (night or day) slightly blurred, a veil for readability and
     * two floodlight beams that switch on when opening and sway slowly.
     */
    private StackPane escenario(Node contenido) {
        fotoFondo = new Region();
        fotoFondo.getStyleClass().add("foto-fondo");
        fotoFondo.setEffect(new GaussianBlur(4));
        fotoFondo.setMouseTransparent(true);
        actualizarFoto();
        Region velo = new Region();
        velo.getStyleClass().add("velo");
        velo.setMouseTransparent(true);
        Pane capaFocos = new Pane(haz(true), haz(false));
        capaFocos.setMouseTransparent(true);
        StackPane s = new StackPane(fotoFondo, velo, capaFocos, contenido);
        s.setMinSize(0, 0);
        return s;
    }

    private SVGPath haz(boolean izquierdo) {
        SVGPath h = new SVGPath();
        h.setContent("M-26 0 L26 0 L330 1100 L-330 1100 Z");
        h.getStyleClass().add("haz");
        h.setEffect(new GaussianBlur(18));
        h.setOpacity(0);
        h.layoutXProperty().bind(scene.widthProperty().multiply(izquierdo ? 0.2 : 0.8));
        h.setLayoutY(-60);
        double giro = izquierdo ? -22 : 22;
        h.getTransforms().add(new javafx.scene.transform.Rotate(giro, 0, 0));
        FadeTransition encender = new FadeTransition(Duration.millis(1600), h);
        encender.setDelay(Duration.millis(izquierdo ? 150 : 350));
        encender.setFromValue(0);
        encender.setToValue(1);
        encender.setInterpolator(Interpolator.EASE_OUT);
        RotateTransition oscilar = new RotateTransition(Duration.seconds(14), h);
        oscilar.setByAngle(izquierdo ? 5 : -5);
        oscilar.setAutoReverse(true);
        oscilar.setCycleCount(RotateTransition.INDEFINITE);
        oscilar.setInterpolator(Interpolator.EASE_BOTH);
        encender.setOnFinished(e -> oscilar.play());
        encender.play();
        return h;
    }

    private void actualizarFoto() {
        if (fotoFondo == null) {
            return;
        }
        Path foto = FabricaAplicacion.CARPETA_WEB.resolve("img").resolve(claro ? "estadio-dia.jpg" : "estadio-noche.jpg");
        fotoFondo.setStyle("-fx-background-image: url('" + foto.toUri() + "'); -fx-background-size: cover; -fx-background-position: center 62%;");
    }

    private void ponerRaiz(Parent raiz) {
        StackPane escena = escenario(raiz);
        escena.getStyleClass().add("raiz");
        if (claro) {
            escena.getStyleClass().add("claro");
        }
        scene.setRoot(escena);
    }

    /** Switches between light and dark mode. */
    void alternarTema() {
        claro = !claro;
        if (claro) {
            scene.getRoot().getStyleClass().add("claro");
        } else {
            scene.getRoot().getStyleClass().remove("claro");
        }
        actualizarFoto();
        botonesTema.forEach(this::rotularTema);
    }

    // Theme buttons of the current screen (one on sign-in and one in the panel).
    private final List<Button> botonesTema = new ArrayList<>();

    /** Labels a theme button with an icon only: sun in dark mode (to light) and moon in light mode (to dark). */
    private void rotularTema(Button b) {
        b.setGraphic(icono(claro ? ICONO_LUNA : ICONO_SOL));
        b.setTooltip(new Tooltip(claro ? "Cambiar a modo oscuro" : "Cambiar a modo claro"));
        b.setAccessibleText(claro ? "Cambiar a modo oscuro" : "Cambiar a modo claro");
    }

    /**
     * Turns the stadium spotlights gold during the crowning, or back to normal.
     *
     * @param activa whether the celebration is on
     */
    void coronacion(boolean activa) {
        if (activa) {
            scene.getRoot().getStyleClass().add("coronacion");
        } else {
            scene.getRoot().getStyleClass().remove("coronacion");
        }
    }

    /**
     * Creates a theme toggle button for the current screen.
     *
     * @return the button
     */
    Button botonTema() {
        Button b = boton("", "fantasma", "icono-solo");
        rotularTema(b);
        b.setOnAction(e -> alternarTema());
        // Those of previous screens.
        botonesTema.removeIf(x -> x.getScene() == null);
        botonesTema.add(b);
        return b;
    }

    /**
     * Creates a styled button that never shrinks below its text.
     *
     * @param texto  button text
     * @param clases extra style classes
     * @return the button
     */
    static Button boton(String texto, String... clases) {
        Button b = new Button(texto);
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.getStyleClass().add("btn");
        b.getStyleClass().addAll(clases);
        return b;
    }

    /**
     * Creates a wrapping label.
     *
     * @param texto  label text
     * @param clases style classes
     * @return the label
     */
    static Label etiqueta(String texto, String... clases) {
        Label l = new Label(texto);
        l.getStyleClass().addAll(clases);
        l.setWrapText(true);
        return l;
    }

    /**
     * Builds the substitution arrows: green for the player coming in, red for the one leaving.
     *
     * @return the icon
     */
    static Node iconoCambio() {
        SVGPath entra = icono(ICONO_ENTRA, "icono-mini", "icono-entra");
        SVGPath sale = icono(ICONO_SALE, "icono-mini", "icono-sale");
        HBox h = new HBox(-6, entra, sale);
        h.setAlignment(Pos.CENTER);
        return h;
    }

    /**
     * Creates a spacer that grows in both directions.
     *
     * @return the spacer
     */
    static Region espacio() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        VBox.setVgrow(r, Priority.ALWAYS);
        return r;
    }

    /** Shows or hides the header labels: format, teams and tournament state. */
    private void mostrarDatosCabecera(boolean visibles) {
        for (Node nodo : List.of(chipEstado, chipFormato, chipEquipos, estado)) {
            nodo.setVisible(visibles);
            nodo.setManaged(visibles);
        }
    }

    /**
     * Tells whether the signed-in user may create, edit or delete.
     *
     * @return {@code true} for an organizer
     */
    boolean puedeEditar() {
        Usuario u = api.getUsuarioActual();
        return u != null && u.puedeEditar();
    }

    /**
     * Tells whether the current user may open a view; «Llaves» also requires a format with brackets.
     *
     * @param vista view key
     * @return {@code true} if it can be opened
     */
    boolean puedeVer(String vista) {
        if (vista.equals("llaves") && !usaLlaves()) {
            return false;
        }
        return puedeEditar() ? !VISTAS_SOLO_VISITANTE.contains(vista) : !VISTAS_SOLO_ADMIN.contains(vista);
    }

    /**
     * Hides editing controls, and removes them from the layout, when the user is a fan.
     *
     * @param nodos editing controls
     */
    void soloAdmin(Node... nodos) {
        boolean admin = puedeEditar();
        for (Node nodo : nodos) {
            nodo.setVisible(admin);
            nodo.setManaged(admin);
        }
    }

    /**
     * Hides editing menu options when the user is a fan; a {@code MenuItem} is not a {@code Node}.
     *
     * @param items editing menu options
     */
    void soloAdmin(MenuItem... items) {
        for (MenuItem item : items) {
            item.setVisible(puedeEditar());
        }
    }

    /**
     * Runs an API action, stores the new state and redraws; errors become an answer instead of an exception.
     *
     * @param ruta   route path
     * @param cuerpo JSON body
     * @return the answer, with {@code ok: false} and the error message when it fails
     */
    Map<String, Object> ejecutar(String ruta, Map<String, Object> cuerpo) {
        Map<String, Object> r;
        try {
            r = api.ejecutar(ruta, cuerpo);
        } catch (ReglaNegocioException e) {
            return mapa("ok", false, "codigo", e.getCodigo(), "error", e.getMessage());
        } catch (Exception e) {
            // The technical detail stays on the console.
            e.printStackTrace();
            return mapa("ok", false, "codigo", "ERROR", "error", alphasport.ui.MensajeUsuario.de(e));
        }
        E = m(r, "estado");
        render();
        return r;
    }

    /** Requests the state again and redraws, for example when a vote expires with nobody acting. */
    void refrescar() {
        if (api.getUsuarioActual() != null) {
            E = api.consultar("estado");
            render();
        }
    }

    /**
     * Shows a short toast message; a blank text is ignored.
     *
     * @param texto message
     */
    void aviso(String texto) {
        if (texto == null || texto.isBlank()) {
            return;
        }
        toast.setText(texto);
        if (animacionToast != null) {
            animacionToast.stop();
        }
        FadeTransition entrar = new FadeTransition(Duration.millis(200), toast);
        entrar.setToValue(1);
        FadeTransition salir = new FadeTransition(Duration.millis(400), toast);
        salir.setToValue(0);
        animacionToast = new SequentialTransition(entrar, new PauseTransition(Duration.seconds(3.5)), salir);
        animacionToast.play();
    }

    private static void mostrarErrorLogin(Label error, Throwable ex) {
        if (!(ex instanceof alphasport.service.ReglaNegocioException)) {
            // An unexpected error also stays on the console for review.
            ex.printStackTrace();
        }
        boolean malCompilado = String.valueOf(ex.getMessage()).contains("Unresolved compilation");
        error.setText(malCompilado
                ? "El programa quedó mal compilado. Ciérrelo, limpie la compilación en VS Code (Java: Clean Java Language Server Workspace) y ábralo de nuevo."
                : alphasport.ui.MensajeUsuario.de(ex));
        error.setWrapText(true);
        error.setVisible(true);
    }

    /** Shows the sign-in screen, with the «Iniciar sesión» and «Registrarse» tabs on the same card. */
    void mostrarLogin() {
        // Without a session there is nothing to check.
        detenerActualizacion();
        ImageView icono = new ImageView(imagen("logo.png"));
        icono.setFitWidth(104);
        icono.setPreserveRatio(true);
        icono.setSmooth(true);
        icono.getStyleClass().add("logo-login");
        VBox logo = new VBox(12, icono, textoMarca(240, true));
        logo.setAlignment(Pos.CENTER);

        // Sign in.
        TextField usuario = new TextField();
        usuario.setPromptText("Usuario");
        PasswordField clave = new PasswordField();
        clave.setPromptText("Contraseña");
        Label error = errorAcceso();
        Button entrar = boton("Entrar al estadio", "primario", "ancho");
        entrar.setDefaultButton(true);
        entrar.setMaxWidth(Double.MAX_VALUE);
        entrar.setOnAction(e -> entrarConCuenta(error, "login", mapa("usuario", usuario.getText(), "clave", clave.getText()), clave));
        VBox formEntrar = formularioAcceso(campoAcceso("Usuario", usuario), campoAcceso("Contraseña", clave), error, entrar);

        // Sign up: the account type comes first, with none chosen by default.
        ToggleGroup tipos = new ToggleGroup();
        HBox opcionesTipo = new HBox(10, tipoCuenta(tipos, "ORGANIZADOR", "Organizador", "Crea y gestiona torneos, equipos, partidos y noticias."),
                tipoCuenta(tipos, "AFICIONADO", "Aficionado", "Sigue resultados y noticias, comenta y califica a los jugadores."));
        TextField nombre = new TextField();
        nombre.setPromptText("Su nombre");
        TextField nuevoUsuario = new TextField();
        nuevoUsuario.setPromptText("Ej.: ana.torres");
        TextField correo = new TextField();
        correo.setPromptText("nombre@correo.com");
        PasswordField nuevaClave = new PasswordField();
        nuevaClave.setPromptText("Su contraseña");
        PasswordField confirmacion = new PasswordField();
        confirmacion.setPromptText("Repita la contraseña");
        Label errorRegistro = errorAcceso();
        Button crear = boton("Crear cuenta", "primario", "ancho");
        crear.setMaxWidth(Double.MAX_VALUE);
        // Username, email, password and confirmation are checked while typing with the service's rules and texts;
        // «Crear cuenta» waits until everything passes. Sign-in checks none of this.
        VBox reglasUsuario = listaReglas();
        VBox reglasClave = listaReglas();
        Label estadoCorreo = pistaEstado();
        Label estadoConfirmacion = pistaEstado();
        Runnable marcarReglas = () -> {
            boolean usuarioBien = marcarReglas(reglasUsuario, alphasport.service.AutenticacionService.reglasUsuario(nuevoUsuario.getText()));
            boolean correoBien = estadoCampo(estadoCorreo, !correo.getText().isBlank(),
                    alphasport.service.AutenticacionService.problemaCorreo(correo.getText()), "Correo válido.");
            boolean claveBien = marcarReglas(reglasClave, alphasport.service.AutenticacionService.reglasClave(nuevaClave.getText()));
            boolean igual = estadoCampo(estadoConfirmacion, !confirmacion.getText().isEmpty(),
                    nuevaClave.getText().equals(confirmacion.getText()) ? null : "Las contraseñas no coinciden.", "Las contraseñas coinciden.");
            crear.setDisable(!(usuarioBien && correoBien && claveBien && igual));
        };
        for (TextField campo : List.of(nuevoUsuario, correo, nuevaClave, confirmacion)) {
            campo.textProperty().addListener((o, antes, ahora) -> marcarReglas.run());
        }
        marcarReglas.run();
        // The chosen type is sent as is: the service only accepts ORGANIZADOR or AFICIONADO and validates the rest.
        crear.setOnAction(e -> entrarConCuenta(errorRegistro, "registro", mapa(
                "tipo", tipos.getSelectedToggle() == null ? "" : tipos.getSelectedToggle().getUserData(),
                "nombre", nombre.getText(), "usuario", nuevoUsuario.getText(), "correo", correo.getText(),
                "clave", nuevaClave.getText(), "confirmacion", confirmacion.getText()), nuevaClave, confirmacion));
        VBox formRegistro = formularioAcceso(campoAcceso("Tipo de cuenta", opcionesTipo), campoAcceso("Nombre", nombre),
                campoAcceso("Usuario", nuevoUsuario, alphasport.service.AutenticacionService.AYUDA_USUARIO), reglasUsuario,
                campoAcceso("Correo", correo), estadoCorreo, campoAcceso("Contraseña", nuevaClave), reglasClave,
                campoAcceso("Confirmar contraseña", confirmacion), estadoConfirmacion, errorRegistro, crear);

        javafx.scene.control.Tab tabEntrar = new javafx.scene.control.Tab("Iniciar sesión", formEntrar);
        javafx.scene.control.Tab tabRegistro = new javafx.scene.control.Tab("Registrarse");
        javafx.scene.control.TabPane pestanas = new javafx.scene.control.TabPane(tabEntrar, tabRegistro);
        pestanas.setTabClosingPolicy(javafx.scene.control.TabPane.TabClosingPolicy.UNAVAILABLE);
        pestanas.getStyleClass().addAll("detalle-pestanas", "pestanas-acceso");
        pestanas.getSelectionModel().selectedItemProperty().addListener((o, antes, ahora) -> {
            // Only the chosen tab has content, so the card fits its own form rather than the tallest one.
            tabEntrar.setContent(ahora == tabEntrar ? formEntrar : null);
            tabRegistro.setContent(ahora == tabRegistro ? formRegistro : null);
            // Enter creates the account in «Registrarse» and signs in in «Iniciar sesión».
            entrar.setDefaultButton(ahora == tabEntrar);
            crear.setDefaultButton(ahora == tabRegistro);
            javafx.application.Platform.runLater(() -> (ahora == tabEntrar ? usuario : nombre).requestFocus());
        });

        VBox tarjeta = new VBox(10, logo, etiqueta("Gestión profesional de campeonatos de fútbol", "sutil", "centro"), pestanas);
        tarjeta.setAlignment(Pos.TOP_CENTER);
        tarjeta.getStyleClass().addAll("vidrio", "login-tarjeta");
        tarjeta.setMaxSize(480, Region.USE_PREF_SIZE);
        // In a short window it scrolls instead of being squashed.
        tarjeta.setMinHeight(Region.USE_PREF_SIZE);
        // Sign-up is taller than a small window: the card scrolls instead of being cut.
        StackPane centrada = new StackPane(tarjeta);
        centrada.setPadding(new Insets(24, 16, 24, 16));
        ScrollPane desplazable = new ScrollPane(centrada);
        desplazable.setFitToWidth(true);
        desplazable.setFitToHeight(true);
        desplazable.getStyleClass().add("desplazable");
        Button tema = botonTema();
        StackPane.setAlignment(tema, Pos.TOP_RIGHT);
        StackPane.setMargin(tema, new Insets(18));
        Label credito = etiqueta(claro ? "Foto: Miguel Ramírez · Unsplash" : "Foto: Josemar Duarte · Unsplash", "credito-foto");
        StackPane.setAlignment(credito, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(credito, new Insets(0, 16, 12, 0));
        StackPane fondo = new StackPane(desplazable, tema, credito);
        fondo.getStyleClass().add("login");
        ponerRaiz(fondo);
        entrada(tarjeta, 350);
        usuario.requestFocus();
    }

    /** Sends «login» or «registro», then opens the application or shows the error; typed passwords are cleared. */
    private void entrarConCuenta(Label error, String ruta, Map<String, Object> datos, PasswordField... claves) {
        try {
            Map<String, Object> r = api.ejecutar(ruta, datos);
            for (PasswordField c : claves) {
                c.clear();
            }
            mostrarPrincipal();
            aviso(s(r, "mensaje"));
        } catch (Exception | Error ex) {
            // Never fails silently: a break while signing in (for example a bad build throwing
            // «Unresolved compilation problem») is shown here instead of doing nothing.
            mostrarErrorLogin(error, ex);
        }
    }

    private static Label errorAcceso() {
        Label error = etiqueta("", "error");
        error.setVisible(false);
        error.managedProperty().bind(error.visibleProperty());
        error.setMaxWidth(Double.MAX_VALUE);
        return error;
    }

    /**
     * Creates the box for a rule list (username or password) that is ticked while typing.
     *
     * @return the empty box
     */
    static VBox listaReglas() {
        VBox lista = new VBox(2);
        lista.getStyleClass().add("reglas-clave");
        return lista;
    }

    /**
     * Draws the rules as met (✓) or pending (○).
     *
     * @param lista  box created by {@link #listaReglas()}
     * @param reglas rules with their state
     * @return {@code true} if every rule is met
     */
    static boolean marcarReglas(VBox lista, List<alphasport.service.AutenticacionService.Regla> reglas) {
        lista.getChildren().clear();
        for (alphasport.service.AutenticacionService.Regla r : reglas) {
            Label regla = etiqueta((r.cumple() ? "✓  " : "○  ") + r.texto(), "regla-clave", r.cumple() ? "cumplida" : "pendiente");
            regla.setAccessibleText(r.texto() + (r.cumple() ? ": cumplida" : ": pendiente"));
            lista.getChildren().add(regla);
        }
        return reglas.stream().allMatch(alphasport.service.AutenticacionService.Regla::cumple);
    }

    /**
     * Creates the hint under a field that tells live whether the value is valid.
     *
     * @return the hidden hint
     */
    static Label pistaEstado() {
        Label pista = etiqueta("", "regla-clave");
        pista.setWrapText(true);
        pista.setMaxWidth(Double.MAX_VALUE);
        pista.managedProperty().bind(pista.visibleProperty());
        pista.setVisible(false);
        return pista;
    }

    /**
     * Shows the problem in red or the success text in green, hiding the hint while nothing is typed.
     *
     * @param pista    hint created by {@link #pistaEstado()}
     * @param escrito  whether something was typed
     * @param problema problem text, or {@code null} if the value is valid
     * @param bien     success text
     * @return {@code true} if something was typed and it is valid
     */
    static boolean estadoCampo(Label pista, boolean escrito, String problema, String bien) {
        pista.setVisible(escrito);
        pista.setText(problema != null ? problema : bien);
        pista.getStyleClass().removeAll("cumplida", "error-campo");
        pista.getStyleClass().add(problema != null ? "error-campo" : "cumplida");
        return escrito && problema == null;
    }

    private static VBox formularioAcceso(Node... nodos) {
        VBox form = new VBox(12, nodos);
        form.setPadding(new Insets(16, 0, 0, 0));
        return form;
    }

    /** Builds a field with its title, the control and an optional hint below. */
    private static VBox campoAcceso(String titulo, Node control, String... pista) {
        Label t = etiqueta(titulo, "campo-titulo");
        t.setMaxWidth(Double.MAX_VALUE);
        VBox campo = new VBox(5, t, control);
        for (String p : pista) {
            Label ayuda = etiqueta(p, "sutil", "pista-campo");
            // The full help, wrapped if needed rather than cut with «…»: for JavaFX to wrap it, the label must be
            // able to take the whole width and grow in height.
            ayuda.setWrapText(true);
            ayuda.setMaxWidth(Double.MAX_VALUE);
            ayuda.setMinHeight(Region.USE_PREF_SIZE);
            campo.getChildren().add(ayuda);
        }
        return campo;
    }

    /** Builds an account-type card, styled like the championship format cards. */
    private static ToggleButton tipoCuenta(ToggleGroup grupo, String rol, String titulo, String descripcion) {
        Label nombre = etiqueta(titulo, "formato-nombre");
        Label texto = etiqueta(descripcion, "formato-desc");
        // Fixed width so the description wraps instead of being cut with «...».
        nombre.setPrefWidth(160);
        texto.setPrefWidth(160);
        VBox contenido = new VBox(4, nombre, texto);
        ToggleButton t = new ToggleButton();
        t.setGraphic(contenido);
        t.setUserData(rol);
        t.setToggleGroup(grupo);
        t.setAlignment(Pos.TOP_LEFT);
        t.getStyleClass().add("tarjeta-formato");
        t.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(t, Priority.ALWAYS);
        t.setPrefWidth(200);
        // Fixed height, like the format cards: wrapped text inside a button does not compute its height well.
        t.setMinHeight(120);
        t.setPrefHeight(120);
        t.setMaxHeight(120);
        return t;
    }

    /** Builds and shows the main window for the signed-in user: sidebar, header and the first view. */
    void mostrarPrincipal() {
        E = api.consultar("estado");
        // New session: without the previous session's half-chosen scores.
        votaciones = new VistaVotaciones(this);
        ImageView logo = new ImageView(imagen("logo.png"));
        logo.setFitWidth(150);
        logo.setPreserveRatio(true);
        logo.getStyleClass().add("logo-lateral");
        logo.setFitWidth(92);
        Node texto = textoMarca(168, false);
        VBox.setMargin(texto, new Insets(8, 0, 2, 0));
        VBox marca = new VBox(2, logo, texto, etiqueta("Gestor de campeonatos", "marca-sub"));
        marca.setAlignment(Pos.CENTER);
        marca.getStyleClass().add("marca-lateral");

        VBox nav = new VBox(6);
        ToggleGroup grupo = new ToggleGroup();
        navegacion.clear();
        if (!puedeVer(vista)) {
            vista = VISTA_INICIAL_VISITANTE;
        }
        for (int i = 0; i < VISTAS.length; i++) {
            String clave = VISTAS[i];
            if ((puedeEditar() ? VISTAS_SOLO_VISITANTE : VISTAS_SOLO_ADMIN).contains(clave)) {
                // The fan does not see Equipos or Reglas; the organizer does not see Votaciones.
                continue;
            }
            if (clave.equals("votaciones") && !vista.equals("votaciones") && (E == null || l(E, "partidos").stream().noneMatch(p -> b(m(p, "votacion"), "abierta")))) {
                // Without open votes the section would only show an empty notice, so it is left out of the menu.
                continue;
            }
            SVGPath icono = new SVGPath();
            icono.setContent(ICONOS_VISTAS[i]);
            icono.getStyleClass().add("icono-nav");
            // The organizer manages matches (pre-match and results); the fan only views them.
            // The organizer sees «Mis campeonatos»; the fan, every active championship.
            String nombre = clave.equals("partidos") && puedeEditar() ? "Gestionar partidos"
                    : clave.equals("campeonatos") && !puedeEditar() ? "Campeonatos activos" : NOMBRES_VISTAS[i];
            ToggleButton b = new ToggleButton(nombre, icono);
            b.setGraphicTextGap(12);
            b.setToggleGroup(grupo);
            b.setMaxWidth(Double.MAX_VALUE);
            b.getStyleClass().add("nav");
            b.setOnAction(e -> mostrarVista(clave));
            navegacion.put(clave, b);
            nav.getChildren().add(b);
            // «Llaves» is always created and only hidden, so it appears as soon as the format has brackets.
            b.setVisible(puedeVer(clave));
            b.setManaged(puedeVer(clave));
        }
        Button historial = boton("Historial", "fantasma");
        historial.setGraphic(icono(ICONO_TROFEO));
        historial.setMaxWidth(Double.MAX_VALUE);
        historial.setOnAction(e -> dialogos.historial());
        Button tema = botonTema();
        Button guia = boton("?", "fantasma", "icono-solo");
        guia.setTooltip(new Tooltip("Cómo usar AlphaSport"));
        guia.setOnAction(e -> dialogos.guia(puedeEditar()));
        HBox pieLateral = new HBox(8, historial, guia, tema);
        HBox.setHgrow(historial, Priority.ALWAYS);
        Usuario usuario = api.getUsuarioActual();
        Label chipRol = etiqueta(usuario.getRol().getNombre() + (usuario.puedeEditar() ? "" : " · solo lectura"), "chip");
        chipRol.setMaxWidth(Double.MAX_VALUE);
        chipRol.setAlignment(Pos.CENTER);
        VBox lateral = new VBox(22, marca, nav, espacio(), new VBox(8, chipRol, pieLateral));
        lateral.getStyleClass().addAll("vidrio", "barra-lateral");
        lateral.setPrefWidth(248);
        lateral.setMinWidth(248);
        BorderPane.setMargin(lateral, new Insets(20, 0, 20, 20));

        titulo.getStyleClass().add("titulo");
        titulo.setWrapText(true);
        chipEstado.getStyleClass().addAll("chip", "chip-estado");
        chipFormato.getStyleClass().add("chip");
        chipEquipos.getStyleClass().add("chip");
        estado.getStyleClass().add("estado-vivo");
        javafx.scene.shape.Circle punto = new javafx.scene.shape.Circle(4.5);
        punto.getStyleClass().add("punto-vivo");
        estado.setGraphic(punto);
        estado.setGraphicTextGap(9);
        estado.setWrapText(true);
        // The state goes in a chip next to the format, with no small captions above the title.
        selector.getStyleClass().add("selector-campeonato");
        selector.setOnAction(e -> {
            int i = selector.getSelectionModel().getSelectedIndex();
            if (!llenandoSelector && i >= 0 && i < codigosSelector.size()) {
                // Another championship, in the same section.
                elegirCampeonato(codigosSelector.get(i), vista);
            }
        });
        filaSelector.getChildren().setAll(etiqueta("Campeonato", "sutil"), selector);
        filaSelector.setAlignment(Pos.CENTER_LEFT);
        mostrar(filaSelector, false);
        VBox info = new VBox(8, titulo, filaSelector, new HBox(8, chipEstado, chipFormato, chipEquipos), estado);
        HBox.setHgrow(info, Priority.ALWAYS);
        btnAvanzar.getStyleClass().addAll("btn", "primario", "grande");
        btnAvanzar.setOnAction(e -> avanzar());
        btnCampeon.getStyleClass().addAll("btn", "dorado");
        btnCampeon.setMinWidth(Region.USE_PREF_SIZE);
        btnCampeon.setOnAction(e -> dialogos.verCampeon());
        soloAdmin(btnAvanzar);
        HBox acciones = new HBox(10, btnAvanzar, btnCampeon, menuArchivo());
        acciones.setAlignment(Pos.CENTER_RIGHT);
        cabeceraTorneo = new HBox(20, info, acciones);
        cabeceraTorneo.setAlignment(Pos.CENTER_LEFT);
        cabeceraTorneo.getStyleClass().addAll("vidrio", "marcador-principal");

        ScrollPane desplazable = new ScrollPane(contenido);
        desplazable.setFitToWidth(true);
        desplazable.getStyleClass().add("desplazable");
        VBox centro = new VBox(20, cabeceraTorneo, desplazable);
        VBox.setVgrow(desplazable, Priority.ALWAYS);
        centro.setPadding(new Insets(20, 20, 20, 20));

        BorderPane armazon = new BorderPane(centro);
        armazon.setLeft(lateral);
        entrada(lateral, 0);
        entrada(cabeceraTorneo, 80);
        toast.getStyleClass().add("aviso");
        toast.setOpacity(0);
        toast.setMouseTransparent(true);
        StackPane.setAlignment(toast, Pos.BOTTOM_CENTER);
        StackPane.setMargin(toast, new Insets(0, 0, 28, 0));
        StackPane raiz = new StackPane(armazon, toast);
        raiz.getStyleClass().add("fondo-app");
        ponerRaiz(raiz);
        // The application uses a plain background; the photo stays on the sign-in screen.
        scene.getRoot().getStyleClass().add("plano");
        boolean seguido = volverAlSeguido();
        if (!puedeEditar()) {
            // The fan returns straight to the followed championship; otherwise they start in «Campeonatos activos» to
            // pick one, even if there is only one (as on the web).
            vista = seguido ? VISTA_INICIAL_VISITANTE : "campeonatos";
        }
        // Without a chosen championship, render() shows the championship list.
        render();
        iniciarActualizacion();
        // The guide shows by itself the first time each account signs in on this computer.
        String cuenta = api.getUsuarioActual().getNombre();
        try {
            java.util.prefs.Preferences p = java.util.prefs.Preferences.userNodeForPackage(Aplicacion.class);
            if (p.get("guia." + cuenta, null) == null) {
                p.put("guia." + cuenta, "vista");
                javafx.application.Platform.runLater(() -> dialogos.guia(puedeEditar()));
            }
        } catch (RuntimeException e) {
            // Without preferences it does not show by itself; it stays under the «?» button.
        }
    }

    /**
     * Returns a fan, on sign-in, to the championship followed on this computer. If it is no longer active it is
     * forgotten with a notice, and the list remains to pick another.
     *
     * @return {@code true} if the followed championship was chosen
     */
    private boolean volverAlSeguido() {
        Usuario u = api.getUsuarioActual();
        String codigo = u == null || puedeEditar() ? null : CampeonatoSeguido.de(u.getNombre());
        if (codigo == null) {
            return false;
        }
        if (b(E, "hay") && codigo.equals(s(m(E, "campeonato"), "codigo"))) {
            return true;
        }
        boolean sigue = l(consultarCampeonatos(), "campeonatos").stream().anyMatch(x -> codigo.equals(s(x, "codigo")));
        if (!sigue) {
            CampeonatoSeguido.recordar(u.getNombre(), null);
            aviso("El campeonato que seguía ya no está en curso. Elija otro.");
            return false;
        }
        try {
            E = m(api.ejecutar("campeonato/elegir", mapa("codigo", codigo)), "estado");
            return true;
        } catch (Exception e) {
            // It could not be reopened: the list remains to choose from.
            return false;
        }
    }

    /** Remembers the championship the fan follows, or forgets it with {@code null}. */
    private void recordarSeguido(String codigo) {
        Usuario u = api.getUsuarioActual();
        if (u != null && !puedeEditar()) {
            CampeonatoSeguido.recordar(u.getNombre(), codigo);
        }
    }

    /** How often to check whether another computer changed the championship, with a minimal database query. */
    static final javafx.util.Duration CADA = javafx.util.Duration.seconds(5);
    private javafx.animation.Timeline actualizador;

    /**
     * Starts live updates: several computers share one database (for example on Neon). Every few seconds the state
     * is requested (the service reloads only when the championship version changed) and the screen redraws only if
     * something changed. It pauses while minimized and waits while another window is open or someone is typing.
     */
    private void iniciarActualizacion() {
        if (actualizador == null) {
            actualizador = new javafx.animation.Timeline(new javafx.animation.KeyFrame(CADA, e -> revisarCambios()));
            actualizador.setCycleCount(javafx.animation.Animation.INDEFINITE);
        }
        actualizador.play();
    }

    private void detenerActualizacion() {
        if (actualizador != null) {
            actualizador.stop();
        }
    }

    void revisarCambios() {
        if (api.getUsuarioActual() == null || stage.isIconified() || !stage.isShowing()) {
            // Minimized: no query, so a hosted database can sleep and costs nothing.
            return;
        }
        boolean otraVentana = javafx.stage.Window.getWindows().stream()
                .anyMatch(w -> w != stage && w.isShowing() && w instanceof Stage);
        if (otraVentana || scene.getFocusOwner() instanceof javafx.scene.control.TextInputControl) {
            // An editor or dialog is open, or someone is typing: check again on the next round.
            return;
        }
        Map<String, Object> nuevo;
        try {
            nuevo = api.consultar("estado");
        } catch (RuntimeException e) {
            // Briefly offline: try again on the next round.
            return;
        }
        if (nuevo != null && !nuevo.equals(E)) {
            String antes = b(E, "hay") ? s(m(E, "campeonato"), "codigo") : null;
            E = nuevo;
            render();
            // The fan did not choose to switch: if another championship now shows (theirs ended and one remained), say so.
            boolean otro = !puedeEditar() && antes != null && b(E, "hay") && !antes.equals(s(m(E, "campeonato"), "codigo"));
            aviso(otro ? "El campeonato que seguía ya no está en curso. Ahora ve «" + s(m(E, "campeonato"), "nombre") + "»."
                    : "Actualizado con los cambios de otro equipo.");
        }
    }

    /** Shows or hides a node, also taking it out of the layout. */
    private static void mostrar(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    /**
     * Shows the championship list when none is chosen: the organizer picks one to manage or creates one; the fan
     * picks one to follow, or sees that none is active.
     */
    private void sinCampeonato() {
        boolean organizador = puedeEditar();
        // The fan's championship ended or was deleted while watching: it is forgotten with a notice.
        Usuario u = api.getUsuarioActual();
        if (!organizador && u != null && CampeonatoSeguido.de(u.getNombre()) != null) {
            recordarSeguido(null);
            // After the general «actualizado» notice, shown when drawing ends, so it is not covered.
            javafx.application.Platform.runLater(() -> aviso("El campeonato que seguía ya no está en curso. Elija otro."));
        }
        titulo.setText(organizador ? "Mis campeonatos" : "Campeonatos activos");
        stage.setTitle("AlphaSport · Gestor de campeonatos");
        // Without a championship there is no format, teams, state or champion for the header.
        mostrarDatosCabecera(false);
        mostrar(btnCampeon, false);
        mostrar(btnAvanzar, false);
        mostrar(filaSelector, false);
        if (cabeceraTorneo != null) {
            cabeceraTorneo.getStyleClass().remove("terminado");
        }
        navegacionSegun(false);
        // Stays in Noticias if it was there (general news still show); otherwise goes to the championship list.
        mostrarVista(vista.equals("noticias") ? "noticias" : "campeonatos");
    }

    /** Shows only the championship list and Noticias when no championship is chosen, as on the web. */
    private void navegacionSegun(boolean hayCampeonato) {
        navegacion.forEach((clave, b) -> mostrar(b, puedeVer(clave)
                && (hayCampeonato || clave.equals("campeonatos") || clave.equals("noticias"))));
    }

    private MenuButton menuArchivo() {
        MenuButton menu = new MenuButton("Archivo");
        menu.setGraphic(icono(ICONO_MENU));
        menu.getStyleClass().addAll("btn", "fantasma", "menu-archivo");
        MenuItem nuevo = new MenuItem("Nuevo campeonato…");
        // One more: the current one stays active in «Mis campeonatos».
        nuevo.setOnAction(e -> dialogos.nuevo(false, false));
        itemSiguiente.setOnAction(e -> siguienteTorneo());
        MenuItem cambiar = itemCambiar;
        cambiar.setOnAction(e -> {
            String texto = b(m(E, "campeonato"), "iniciado")
                    ? "Se conservarán los equipos con su DT y jugadores, pero se borrarán el fixture y todos los resultados del campeonato actual. ¿Continuar?"
                    : "Puede escoger otro formato y otras reglas. Los equipos registrados se conservan. ¿Continuar?";
            if (dialogos.confirmar("Cambiar formato", texto, "Continuar")) {
                dialogos.nuevo(false, true);
            }
        });
        MenuItem terminar = itemTerminar;
        terminar.setOnAction(e -> {
            Map<String, Object> c = m(E, "campeonato");
            if (c != null) {
                terminarCampeonato(s(c, "codigo"), s(c, "nombre"), b(c, "terminado"));
            }
        });
        MenuItem cancelar = itemEliminar;
        cancelar.getStyleClass().add("opcion-peligro");
        cancelar.setOnAction(e -> {
            Map<String, Object> c = m(E, "campeonato");
            if (c != null) {
                eliminarCampeonato(s(c, "codigo"), s(c, "nombre"));
            }
        });
        MenuItem respaldo = itemRespaldo;
        respaldo.setOnAction(e -> guardarRespaldo());
        MenuItem abrir = new MenuItem("Restaurar copia de seguridad…");
        abrir.setOnAction(e -> abrirRespaldo());
        MenuItem exportar = itemExportar;
        exportar.setOnAction(e -> exportarHistorial());
        MenuItem historial = new MenuItem("Historial de campeonatos");
        historial.setOnAction(e -> dialogos.historial());
        MenuItem sesion = new MenuItem("Cerrar sesión");
        sesion.setOnAction(e -> {
            try {
                api.ejecutar("logout", mapa());
            } catch (Exception ignorado) {
                // Signing out never fails.
            }
            // The next organizer lands on whatever needs attention.
            pestanaNoticias = null;
            pestanaPartidos = "previa";
            mostrarLogin();
        });
        // Backups are for the owning organizer only.
        soloAdmin(nuevo, itemSiguiente, cambiar, terminar, cancelar, respaldo, abrir);
        MenuItem salir = new MenuItem("Salir");
        salir.setOnAction(e -> stage.close());
        menu.getItems().addAll(nuevo, itemSiguiente, cambiar, terminar, cancelar, new SeparatorMenuItem(), respaldo, abrir, exportar,
                historial, new SeparatorMenuItem(), sesion, salir);
        return menu;
    }

    /**
     * Enables the File menu options for the championship, as on the web: without a championship there is nothing to
     * end, change or save; without teams there is no backup, and without played matches no history to export.
     */
    void actualizarMenuArchivo() {
        Map<String, Object> c = b(E, "hay") ? m(E, "campeonato") : null;
        int equipos = c == null ? 0 : l(E, "equipos").size();
        long jugados = c == null ? 0 : l(E, "partidos").stream().filter(p -> b(p, "jugado")).count();
        itemCambiar.setDisable(c == null);
        itemEliminar.setDisable(c == null);
        itemTerminar.setDisable(c == null || (!b(c, "terminado") && jugados == 0));
        itemRespaldo.setDisable(c == null || equipos == 0);
        itemExportar.setDisable(c == null || jugados == 0);
        if (c == null) {
            itemSiguiente.setDisable(true);
        }
    }

    /** Starts the Clausura of a short tournament or a league's next season, with promotions when it has divisions. */
    private void siguienteTorneo() {
        Map<String, Object> c = m(E, "campeonato");
        boolean liga = b(c, "esLiga");
        boolean conDivisiones = l(c, "divisiones").size() > 1;
        String actual = s(c, "nombre");
        // Suggested name: «Apertura» -> «Clausura»; in a league the final number goes up («Temporada 1» -> «Temporada 2»).
        java.util.regex.Matcher numero = java.util.regex.Pattern.compile("(\\d+)$").matcher(actual);
        String sugerido = !liga ? actual.replace("Apertura", "Clausura")
                : numero.find() ? actual.substring(0, numero.start()) + (Long.parseLong(numero.group(1)) + 1) : actual + " 2";
        String texto = liga
                ? "Se creará la nueva temporada con los mismos equipos, plantillas y reglas."
                + (conDivisiones && n(c, "ascensos") > 0 ? "\nSuben los " + n(c, "ascensos") + " primeros y bajan los " + n(c, "ascensos") + " últimos de cada división." : "")
                + "\nNombre de la nueva temporada:"
                : "Se creará un torneo nuevo con los mismos equipos, plantillas y reglas.\nNombre del nuevo torneo:";
        String nombre = dialogos.pedirTexto(liga ? "Nueva temporada" : "Siguiente torneo corto", texto, sugerido);
        if (nombre == null || nombre.isBlank()) {
            return;
        }
        Map<String, Object> r = ejecutar("siguiente", mapa("nombre", nombre));
        if (!b(r, "ok")) {
            dialogos.mensaje("Error", s(r, "error"));
            return;
        }
        mostrarVista("equipos");
        if (!s(r, "mensaje").isEmpty()) {
            dialogos.mensaje("Ascensos y descensos", "Se creó «" + nombre + "». El torneo anterior quedó en el historial.\n\n" + s(r, "mensaje"));
        } else {
            aviso("Se creó «" + nombre + "». El torneo anterior quedó en el historial.");
        }
    }

    private void guardarRespaldo() {
        FileChooser selector = new FileChooser();
        selector.setTitle("Guardar copia de seguridad");
        selector.setInitialFileName(nombreArchivo(s(m(E, "campeonato"), "nombre")) + ".dat");
        selector.getExtensionFilters().add(new FileChooser.ExtensionFilter("Respaldo de AlphaSport", "*.dat"));
        File archivo = selector.showSaveDialog(stage);
        if (archivo == null) {
            return;
        }
        try {
            // Through the controller: permission checked and data up to date.
            Files.write(archivo.toPath(), api.respaldo().datos());
            aviso("Copia de seguridad guardada en " + archivo.getName());
        } catch (Exception e) {
            dialogos.mensaje("No se pudo completar", alphasport.ui.MensajeUsuario.de(e));
        }
    }

    private void abrirRespaldo() {
        FileChooser selector = new FileChooser();
        selector.setTitle("Restaurar copia de seguridad");
        selector.getExtensionFilters().add(new FileChooser.ExtensionFilter("Respaldo de AlphaSport", "*.dat"));
        File archivo = selector.showOpenDialog(stage);
        if (archivo == null) {
            return;
        }
        try {
            E = m(api.abrirRespaldo(Files.readAllBytes(archivo.toPath())), "estado");
            render();
            aviso("Se abrió «" + s(m(E, "campeonato"), "nombre") + "».");
        } catch (Exception e) {
            dialogos.mensaje("No se pudo completar", alphasport.ui.MensajeUsuario.de(e));
        }
    }

    /** Exports the championship history to a .txt; the controller gives the text, with permission and fresh data. */
    private void exportarHistorial() {
        try {
            guardarTexto(s(m(E, "campeonato"), "nombre"), new String(api.historialEnTexto().datos(), StandardCharsets.UTF_8));
        } catch (ReglaNegocioException e) {
            dialogos.mensaje("No se pudo completar", alphasport.ui.MensajeUsuario.de(e));
        }
    }

    /**
     * Asks where to save a text file and writes it.
     *
     * @param nombre suggested name, without extension
     * @param texto  file contents
     */
    void guardarTexto(String nombre, String texto) {
        FileChooser selector = new FileChooser();
        selector.setTitle("Guardar archivo de texto");
        selector.setInitialFileName(nombreArchivo(nombre) + ".txt");
        File archivo = selector.showSaveDialog(stage);
        if (archivo == null) {
            return;
        }
        try {
            Files.writeString(archivo.toPath(), texto.replaceAll("\r?\n", "\r\n"), StandardCharsets.UTF_8);
            aviso("Archivo guardado: " + archivo.getName());
        } catch (Exception e) {
            dialogos.mensaje("No se pudo completar", alphasport.ui.MensajeUsuario.de(e));
        }
    }

    /**
     * Builds a file name from a text, keeping only letters, digits, {@code -} and {@code _}.
     *
     * @param nombre source text
     * @return the file name, or {@code campeonato} if nothing is left
     */
    static String nombreArchivo(String nombre) {
        String limpio = nombre.trim().replaceAll("[^a-zA-Z0-9-_]+", "_");
        return limpio.isEmpty() ? "campeonato" : limpio;
    }

    /** Closes the round and advances the championship, or starts the next season once it has ended. */
    void avanzar() {
        Map<String, Object> c = m(E, "campeonato");
        if (b(c, "terminado")) {
            if (b(c, "puedeSiguiente")) {
                // League or short tournament: the next season applies promotions and relegations.
                siguienteTorneo();
                return;
            }
            ejecutar("archivar", mapa());
            dialogos.nuevo(false, false);
            return;
        }
        boolean iniciaba = !b(c, "iniciado");
        Map<String, Object> r = ejecutar("avanzar", mapa());
        if (!b(r, "ok")) {
            dialogos.mensaje("No se puede avanzar", s(r, "error"));
            return;
        }
        if (b(m(E, "campeonato"), "terminado")) {
            mostrarVista(l(E, "llaves").isEmpty() ? "posiciones" : "llaves");
            dialogos.verCampeon();
            aviso("El campeonato quedó guardado en el historial. Use «" + textoTerminado(m(E, "campeonato")) + "» para el siguiente.");
        } else {
            if (iniciaba) {
                mostrarVista("partidos");
            }
            aviso(s(r, "mensaje"));
        }
    }

    /** Redraws the header, menu and current view from the latest state. */
    void render() {
        if (!b(E, "hay")) {
            // It ended, was deleted or one must be chosen.
            sinCampeonato();
            return;
        }
        Map<String, Object> c = m(E, "campeonato");
        mostrarDatosCabecera(true);
        mostrar(btnAvanzar, puedeEditar());
        navegacionSegun(true);
        actualizarSelector();
        // The fan returns to this championship on the next sign-in.
        recordarSeguido(s(c, "codigo"));
        titulo.setText(s(c, "nombre"));
        stage.setTitle(s(c, "nombre") + " · AlphaSport");
        chipFormato.setText(s(c, "formatoNombre"));
        chipEquipos.setText(n(c, "equiposActivos") + " equipos");
        estado.setText(s(c, "estado"));
        boolean terminado = b(c, "terminado");
        chipEstado.setText(terminado ? "Terminado" : b(c, "iniciado") ? "En curso" : "Por iniciar");
        btnAvanzar.setText(terminado ? textoTerminado(c) : b(c, "iniciado") ? "Cerrar ronda y avanzar" : "Iniciar campeonato");
        btnAvanzar.getStyleClass().remove("dorado");
        if (terminado) {
            btnAvanzar.getStyleClass().add("dorado");
        }
        // «Ver campeón» and the gold header only exist once there is a champion.
        btnCampeon.setVisible(terminado);
        btnCampeon.setManaged(terminado);
        if (cabeceraTorneo != null) {
            cabeceraTorneo.getStyleClass().remove("terminado");
            if (terminado) {
                cabeceraTorneo.getStyleClass().add("terminado");
            }
        }
        estado.getStyleClass().removeAll("en-juego", "terminado");
        estado.getStyleClass().add(terminado ? "terminado" : "en-juego");
        itemSiguiente.setDisable(!b(c, "puedeSiguiente"));
        actualizarMenuArchivo();
        itemSiguiente.setText(s(c, "textoSiguiente").isEmpty() ? "Siguiente torneo corto (Clausura)…" : s(c, "textoSiguiente"));
        // Without brackets (league format) the «Llaves» button leaves the sidebar.
        ToggleButton botonLlaves = navegacion.get("llaves");
        if (botonLlaves != null) {
            botonLlaves.setVisible(puedeVer("llaves"));
            botonLlaves.setManaged(puedeVer("llaves"));
        }
        // «Votaciones (2)»: how many matches the fan can vote on now.
        ToggleButton botonVotaciones = navegacion.get("votaciones");
        if (botonVotaciones != null) {
            long abiertas = l(E, "partidos").stream().filter(TiempoVotacion::abierta).count();
            botonVotaciones.setText(abiertas == 0 ? "Votaciones" : "Votaciones (" + abiertas + ")");
        }
        mostrarVista(vista);
    }

    /**
     * Tells whether the championship format can have brackets (every format except a league).
     *
     * @return {@code true} if it has brackets
     */
    boolean usaLlaves() {
        Map<String, Object> c = m(E, "campeonato");
        // Without a championship there are no brackets to show.
        return c != null && !Boolean.FALSE.equals(c.get("usaLlaves"));
    }

    /**
     * Opens a view, falling back to an allowed one when the user may not see it.
     *
     * @param nombre view key
     */
    void mostrarVista(String nombre) {
        if (nombre.equals("llaves") && !usaLlaves()) {
            // Without brackets, the table decides the champion.
            nombre = "posiciones";
        }
        if (!puedeVer(nombre)) {
            nombre = VISTA_INICIAL_VISITANTE;
        }
        // Without a chosen championship the other views would show stale data, so go to the championship list.
        // News does not depend on a chosen championship: the general news show.
        if (!b(E, "hay") && !nombre.equals("noticias") && !nombre.equals("perfil")) {
            nombre = "campeonatos";
        }
        vista = nombre;
        ToggleButton b = navegacion.get(nombre);
        if (b != null) {
            b.setSelected(true);
        }
        Node nodo = switch (nombre) {
            case "campeonatos" -> vistaCampeonatos();
            case "partidos" -> vistaPartidos();
            case "votaciones" -> vistaVotaciones();
            case "posiciones" -> vistaPosiciones();
            case "llaves" -> vistaLlaves();
            case "sanciones" -> vistaEstadisticas();
            case "reglas" -> vistaReglas();
            case "noticias" -> vistaNoticias();
            case "perfil" -> vistaPerfil();
            default -> vistaEquipos();
        };
        contenido.getChildren().setAll(nodo);
        // The view slides up and fades in only when changing section, not on every save.
        if (!nombre.equals(vistaAnimada)) {
            vistaAnimada = nombre;
            entrada(nodo, 0);
        }
    }

    /**
     * Animates a soft entrance: the node rises 14 px and fades in with the web's ease-out curve.
     *
     * @param nodo    node to animate
     * @param retraso delay in milliseconds
     */
    static void entrada(Node nodo, int retraso) {
        nodo.setOpacity(0);
        nodo.setTranslateY(14);
        FadeTransition aparecer = new FadeTransition(Duration.millis(550), nodo);
        aparecer.setToValue(1);
        TranslateTransition subir = new TranslateTransition(Duration.millis(550), nodo);
        subir.setToY(0);
        ParallelTransition t = new ParallelTransition(aparecer, subir);
        t.setInterpolator(Interpolator.SPLINE(.22, 1, .36, 1));
        aparecer.setInterpolator(Interpolator.SPLINE(.22, 1, .36, 1));
        subir.setInterpolator(Interpolator.SPLINE(.22, 1, .36, 1));
        t.setDelay(Duration.millis(retraso));
        t.play();
    }

    /* Each view opens with its own glass panel holding the title, help and filters. */
    private VBox seccion(String titulo, String ayuda, Node... derecha) {
        VBox textos = new VBox(4, etiqueta(titulo, "h2"));
        if (ayuda != null) {
            textos.getChildren().add(etiqueta(ayuda, "sutil"));
        }
        HBox.setHgrow(textos, Priority.ALWAYS);
        HBox cabecera = new HBox(10, textos);
        cabecera.getChildren().addAll(derecha);
        cabecera.setAlignment(Pos.CENTER_LEFT);
        cabecera.getStyleClass().addAll("vidrio", "cabecera-vista");
        VBox caja = new VBox(18, cabecera);
        caja.getStyleClass().add("vista");
        return caja;
    }

    private Node vacio(String texto) {
        Label l = etiqueta(texto, "vacio");
        l.setMaxWidth(Double.MAX_VALUE);
        l.getStyleClass().add("vidrio");
        return l;
    }

    /** Queries the championships the user sees and, for an organizer, those without organizer («campeonatos»). */
    private Map<String, Object> consultarCampeonatos() {
        try {
            return api.consultar("campeonatos");
        } catch (ReglaNegocioException e) {
            return mapa("ok", false, "error", alphasport.ui.MensajeUsuario.de(e), "campeonatos", List.of(), "sinOrganizador", List.of());
        }
    }

    /**
     * Builds «Mi perfil» for both roles: name and email, email verification and password change. The account is
     * the session's; requests never say whose it is.
     */
    private Node vistaPerfil() {
        VBox caja = seccion("Mi perfil", "Sus datos de acceso. El nombre de usuario no se puede cambiar.");
        Map<String, Object> p;
        try {
            p = m(api.consultar("perfil"), "perfil");
        } catch (RuntimeException e) {
            caja.getChildren().add(vacio(alphasport.ui.MensajeUsuario.de(e)));
            return caja;
        }
        boolean verificado = b(p, "correoVerificado");
        // Personal data.
        TextField nombre = new TextField(s(p, "nombre"));
        TextField correo = new TextField(s(p, "correo"));
        PasswordField claveCorreo = new PasswordField();
        claveCorreo.setPromptText("Solo si cambia el correo");
        Label insignia = etiqueta(verificado ? "Correo verificado" : "Correo sin verificar", "chip", verificado ? "insignia-verificado" : "insignia-sin-verificar");
        Label estadoCorreo = pistaEstado();
        VBox campoClaveCorreo = campoAcceso("Contraseña actual (para cambiar el correo)", claveCorreo);
        campoClaveCorreo.managedProperty().bind(campoClaveCorreo.visibleProperty());
        Runnable revisarCorreo = () -> {
            boolean otro = !correo.getText().trim().equalsIgnoreCase(s(p, "correo"));
            campoClaveCorreo.setVisible(otro);
            estadoCampo(estadoCorreo, otro, alphasport.service.AutenticacionService.problemaCorreo(correo.getText()), "Correo válido. Quedará sin verificar.");
        };
        correo.textProperty().addListener((o, a, n) -> revisarCorreo.run());
        revisarCorreo.run();
        Label errorDatos = errorAcceso();
        Button guardar = boton("Guardar datos", "primario");
        guardar.setOnAction(e -> accionPerfil(errorDatos, "perfil/datos", mapa("nombre", nombre.getText(), "correo", correo.getText(),
                "claveActual", claveCorreo.getText())));
        VBox datos = bloquePerfil("Mis datos", etiqueta("Usuario: " + s(p, "usuario") + " · " + s(p, "rol"), "sutil"),
                campoAcceso("Nombre", nombre), new HBox(8, etiqueta("Correo", "campo-titulo"), insignia), correo, estadoCorreo,
                campoClaveCorreo, errorDatos, guardar);
        // Email verification, only when pending.
        VBox verificar = null;
        if (!verificado) {
            TextField codigo = new TextField();
            codigo.setPromptText("6 dígitos");
            Label errorCodigo = errorAcceso();
            Button enviar = boton("Enviar código", "fantasma");
            enviar.setOnAction(e -> accionPerfil(errorCodigo, "perfil/codigo", mapa()));
            Button comprobar = boton("Verificar", "primario");
            comprobar.setOnAction(e -> accionPerfil(errorCodigo, "perfil/verificar", mapa("codigo", codigo.getText())));
            verificar = bloquePerfil("Verificar correo",
                    b(p, "demostracion") ? etiqueta("Modo demostración: no se envían correos reales. El código aparece en una ventana.", "chip", "aviso-demo") : new Region(),
                    etiqueta(b(p, "codigoPendiente") ? "Ya pidió un código: escríbalo abajo. Puede pedir otro si no le llegó."
                            : "Pida un código de 6 dígitos. Vence en 15 minutos y tiene 5 intentos.", "sutil"),
                    enviar, campoAcceso("Código", codigo), errorCodigo, comprobar);
        }
        // Password change.
        PasswordField actual = new PasswordField(), nueva = new PasswordField(), confirmacion = new PasswordField();
        VBox reglas = listaReglas();
        Label estadoConfirmacion = pistaEstado();
        Label errorClave = errorAcceso();
        Button cambiar = boton("Cambiar contraseña", "primario");
        Runnable revisarClave = () -> {
            boolean claveBien = marcarReglas(reglas, alphasport.service.AutenticacionService.reglasClave(nueva.getText()));
            boolean igual = estadoCampo(estadoConfirmacion, !confirmacion.getText().isEmpty(),
                    nueva.getText().equals(confirmacion.getText()) ? null : "Las contraseñas no coinciden.", "Las contraseñas coinciden.");
            cambiar.setDisable(!(claveBien && igual && !actual.getText().isEmpty()));
        };
        for (PasswordField campo : List.of(actual, nueva, confirmacion)) {
            campo.textProperty().addListener((o, a, n) -> revisarClave.run());
        }
        revisarClave.run();
        cambiar.setOnAction(e -> {
            accionPerfil(errorClave, "perfil/clave", mapa("claveActual", actual.getText(), "clave", nueva.getText(), "confirmacion", confirmacion.getText()));
            actual.clear();
            nueva.clear();
            confirmacion.clear();
        });
        VBox clave = bloquePerfil("Cambiar contraseña", campoAcceso("Contraseña actual", actual), campoAcceso("Contraseña nueva", nueva), reglas,
                campoAcceso("Confirmar contraseña nueva", confirmacion), estadoConfirmacion, errorClave, cambiar);
        javafx.scene.layout.FlowPane bloques = new javafx.scene.layout.FlowPane(16, 16);
        bloques.getChildren().add(datos);
        if (verificar != null) {
            bloques.getChildren().add(verificar);
        }
        bloques.getChildren().add(clave);
        caja.getChildren().add(bloques);
        return caja;
    }

    private static VBox bloquePerfil(String titulo, Node... nodos) {
        VBox bloque = new VBox(10, etiqueta(titulo, "h3"));
        bloque.getChildren().addAll(nodos);
        bloque.getStyleClass().addAll("vidrio", "tarjeta");
        bloque.setPadding(new Insets(16));
        bloque.setPrefWidth(340);
        return bloque;
    }

    /** Sends a profile action, then reports and redraws the profile, or shows the error in its block. */
    private void accionPerfil(Label error, String ruta, Map<String, Object> datos) {
        try {
            Map<String, Object> r = api.ejecutar(ruta, datos);
            aviso(s(r, "mensaje"));
            mostrarVista("perfil");
        } catch (Exception ex) {
            error.setText(alphasport.ui.MensajeUsuario.de(ex));
            error.setWrapText(true);
            error.setVisible(true);
        }
    }

    /**
     * Builds one card per championship. Organizer: their own (the managed one highlighted) and those they can take,
     * or an invitation to create the first one. Fan: every active championship, to pick one to follow.
     */
    private Node vistaCampeonatos() {
        Map<String, Object> r = consultarCampeonatos();
        List<Map<String, Object>> lista = l(r, "campeonatos"), sin = l(r, "sinOrganizador");
        String actual = b(E, "hay") ? s(m(E, "campeonato"), "codigo") : "";
        if (!puedeEditar()) {
            VBox caja = seccion("Campeonatos activos", "Elija el campeonato que quiere seguir. "
                    + "Puede cambiar cuando quiera desde aquí o desde la cabecera.");
            if (lista.isEmpty()) {
                caja.getChildren().add(vacio("Todavía no hay campeonatos en curso. Cuando un organizador cree uno, aparecerá aquí."));
            } else {
                FlowPane tarjetas = new FlowPane(14, 14);
                lista.forEach(x -> tarjetas.getChildren().add(tarjetaCampeonato(x, s(x, "codigo").equals(actual), false)));
                caja.getChildren().add(tarjetas);
            }
            return caja;
        }
        // This view is mainly for managing (the header); creating another championship is secondary.
        Button nuevo = boton("+ Nuevo campeonato");
        nuevo.setOnAction(e -> dialogos.nuevo(false, false));
        VBox caja = seccion("Mis campeonatos", "Cada campeonato tiene sus propios equipos, partidos y resultados. Elija cuál gestionar.", nuevo);
        if (lista.isEmpty()) {
            Button primero = boton("Crear mi primer campeonato", "primario");
            primero.setOnAction(e -> dialogos.nuevo(false, false));
            VBox invitacion = new VBox(14, etiqueta("Todavía no tiene campeonatos. Cree el primero: después registra sus equipos y lo inicia.", "sutil", "centro"), primero);
            invitacion.setAlignment(Pos.CENTER);
            invitacion.setPadding(new Insets(36, 20, 36, 20));
            invitacion.getStyleClass().add("vidrio");
            caja.getChildren().add(invitacion);
        } else {
            FlowPane tarjetas = new FlowPane(14, 14);
            lista.forEach(x -> tarjetas.getChildren().add(tarjetaCampeonato(x, s(x, "codigo").equals(actual), false)));
            caja.getChildren().add(tarjetas);
        }
        if (!sin.isEmpty()) {
            FlowPane tarjetas = new FlowPane(14, 14);
            sin.forEach(x -> tarjetas.getChildren().add(tarjetaCampeonato(x, false, true)));
            caja.getChildren().addAll(etiqueta("Campeonatos sin organizador", "titulo-seccion"),
                    etiqueta("Quedaron de antes de que hubiera varios campeonatos. El primero que lo tome pasa a gestionarlo.", "sutil"), tarjetas);
        }
        return caja;
    }

    private Node tarjetaCampeonato(Map<String, Object> x, boolean actual, boolean paraTomar) {
        String codigo = s(x, "codigo"), nombre = s(x, "nombre");
        Label titulo = etiqueta(nombre, "h3");
        HBox.setHgrow(titulo, Priority.ALWAYS);
        titulo.setMaxWidth(Double.MAX_VALUE);
        HBox cabecera = new HBox(8, titulo);
        boolean organizador = puedeEditar();
        if (actual) {
            cabecera.getChildren().add(etiqueta(organizador ? "Gestionando" : "Viendo", "chip", "chip-actual"));
        }
        FlowPane chips = new FlowPane(6, 6, etiqueta(s(x, "formatoNombre"), "chip"), etiqueta(s(x, "estado"), "chip"),
                etiqueta(n(x, "equipos") + " equipos", "chip"));
        int jugados = n(x, "partidosJugados"), total = n(x, "partidos");
        javafx.scene.control.ProgressBar barra = new javafx.scene.control.ProgressBar(total == 0 ? 0 : (double) jugados / total);
        barra.setMaxWidth(Double.MAX_VALUE);
        barra.getStyleClass().add("progreso");
        barra.setAccessibleText(jugados + " de " + total + " partidos jugados");
        Label avance = etiqueta(total == 0 ? "Todavía sin fixture" : jugados + " de " + total + " partidos jugados", "sutil");
        HBox botones = new HBox(8);
        if (!organizador) {
            Button seguir = actual ? boton("Seguir viendo") : boton("Entrar", "primario");
            seguir.setOnAction(e -> elegirCampeonato(codigo, VISTA_INICIAL_VISITANTE));
            botones.getChildren().add(seguir);
        } else if (paraTomar) {
            Button tomar = boton("Tomar y gestionar", "primario");
            tomar.setOnAction(e -> tomarCampeonato(codigo));
            botones.getChildren().add(tomar);
        } else {
            Button gestionar = boton(actual ? "Seguir gestionando" : "Gestionar");
            gestionar.setOnAction(e -> elegirCampeonato(codigo, "equipos"));
            Button terminar = boton("Terminar…", "mini", "fantasma");
            // Without played matches there is nothing to keep in the history.
            terminar.setDisable(jugados == 0);
            terminar.setOnAction(e -> terminarCampeonato(codigo, nombre, "Terminado".equals(s(x, "estado"))));
            Button eliminar = boton("Eliminar…", "mini", "peligro");
            eliminar.setOnAction(e -> eliminarCampeonato(codigo, nombre));
            // Secondary actions grouped on the right.
            botones.getChildren().addAll(gestionar, espacio(), terminar, eliminar);
            botones.setAlignment(Pos.CENTER_LEFT);
        }
        // «Registre los equipos y pulse Iniciar…» is for the organizer; the fan only sees that it has not started.
        String fase = !organizador && "Por iniciar".equals(s(x, "estado")) ? "Todavía no empieza." : s(x, "fase");
        VBox tarjeta = new VBox(10, cabecera, chips, etiqueta(fase, "sutil"), barra, avance, botones);
        if (!organizador) {
            // The fan sees who organizes each championship; the organizer already knows they are theirs.
            String quien = s(x, "organizador");
            tarjeta.getChildren().add(1, etiqueta("Organiza: " + (quien.isEmpty() ? "sin organizador" : quien), "sutil"));
        }
        tarjeta.getStyleClass().addAll("vidrio", "tarjeta-campeonato");
        if (actual) {
            tarjeta.getStyleClass().add("actual");
        }
        tarjeta.setPrefWidth(330);
        return tarjeta;
    }

    /** Switches to managing (organizer) or following (fan) the championship and opens the given section. */
    private void elegirCampeonato(String codigo, String irA) {
        Map<String, Object> r = ejecutar("campeonato/elegir", mapa("codigo", codigo));
        if (!b(r, "ok")) {
            dialogos.mensaje("Error", s(r, "error"));
            if ("CAMPEONATO".equals(s(r, "codigo")) && vista.equals("campeonatos")) {
                // No longer active: the list refreshes.
                mostrarVista("campeonatos");
            }
            return;
        }
        mostrarVista(irA);
    }

    private void tomarCampeonato(String codigo) {
        Map<String, Object> r = ejecutar("campeonato/tomar", mapa("codigo", codigo));
        if (!b(r, "ok")) {
            dialogos.mensaje("Error", s(r, "error"));
            return;
        }
        mostrarVista("equipos");
        aviso(s(r, "mensaje"));
    }

    /** Ends a championship: it moves to the history and stops being active; the others stay as they are. */
    private void terminarCampeonato(String codigo, String nombre, boolean conCampeon) {
        if (!dialogos.confirmar("Terminar campeonato", "«" + nombre + "» pasará al historial con sus resultados ("
                + (conCampeon ? "con su campeón" : "como «sin terminar»") + ") y dejará de estar en curso. Sus otros campeonatos siguen igual. ¿Terminarlo?",
                "Sí, terminarlo")) {
            return;
        }
        Map<String, Object> r = ejecutar("campeonato/terminar", mapa("codigo", codigo));
        if (!b(r, "ok")) {
            dialogos.mensaje("Error", s(r, "error"));
            return;
        }
        mostrarVista("campeonatos");
        aviso(s(r, "mensaje"));
    }

    /** Deletes a championship without archiving it (chosen and cancelled, as from the File menu). */
    private void eliminarCampeonato(String codigo, String nombre) {
        if (!dialogos.confirmar("Eliminar campeonato", "Se descartará «" + nombre + "» por completo (equipos, partidos y resultados) "
                + "y no quedará en el historial. Esta acción no se puede deshacer. ¿Eliminarlo?", "Sí, eliminarlo")) {
            return;
        }
        if (!b(E, "hay") || !codigo.equals(s(m(E, "campeonato"), "codigo"))) {
            Map<String, Object> elegido = ejecutar("campeonato/elegir", mapa("codigo", codigo));
            if (!b(elegido, "ok")) {
                dialogos.mensaje("Error", s(elegido, "error"));
                return;
            }
        }
        Map<String, Object> r = ejecutar("cancelar", mapa());
        if (!b(r, "ok")) {
            dialogos.mensaje("Error", s(r, "error"));
            return;
        }
        mostrarVista("campeonatos");
        aviso("Se eliminó «" + nombre + "».");
    }

    /**
     * Updates the header selector that switches championship without going back to the list: the organizer among
     * theirs and the fan among all active ones. It only shows when there is more than one.
     */
    private void actualizarSelector() {
        if (!b(E, "hay")) {
            mostrar(filaSelector, false);
            return;
        }
        selector.setAccessibleText(puedeEditar() ? "Campeonato que gestiona" : "Campeonato que sigue");
        List<Map<String, Object>> lista = l(consultarCampeonatos(), "campeonatos");
        String actual = s(m(E, "campeonato"), "codigo");
        llenandoSelector = true;
        try {
            codigosSelector = lista.stream().map(x -> s(x, "codigo")).toList();
            selector.getItems().setAll(lista.stream().map(x -> s(x, "nombre")).toList());
            selector.getSelectionModel().select(codigosSelector.indexOf(actual));
        } finally {
            llenandoSelector = false;
        }
        mostrar(filaSelector, lista.size() > 1);
    }

    private Node vistaEquipos() {
        boolean iniciado = b(m(E, "campeonato"), "iniciado");
        TextField nombre = new TextField();
        nombre.setPromptText("Nombre del equipo");
        nombre.setPrefWidth(240);
        // The help text is not cut when space is short.
        nombre.setMinWidth(200);
        nombre.setDisable(iniciado);
        Button agregar = boton("Agregar");
        agregar.setDisable(iniciado);
        Runnable rapido = () -> {
            if (nombre.getText().isBlank()) {
                return;
            }
            Map<String, Object> r = ejecutar("equipo/rapido", mapa("nombre", nombre.getText()));
            if (!b(r, "ok")) {
                aviso(s(r, "error"));
            }
        };
        agregar.setOnAction(e -> rapido.run());
        nombre.setOnAction(e -> rapido.run());
        Button completo = boton("+ Con plantilla", "fantasma");
        completo.setDisable(iniciado);
        completo.setOnAction(e -> dialogos.equipo(null));
        // No «Datos de prueba» here: invented teams confused users.
        soloAdmin(nombre, agregar, completo);
        VBox caja = seccion("Equipos", !puedeEditar() ? "Equipos inscritos, con su director técnico y plantilla."
                : iniciado
                ? "El campeonato ya inició: puede editar nombre, DT y jugadores, pero no agregar equipos nuevos."
                : "Registre los equipos (mínimo 2) y pulse «Iniciar campeonato» para generar el fixture automáticamente.",
                nombre, agregar, completo);
        Map<String, Object> c = m(E, "campeonato");
        if (puedeEditar() && b(c, "esLiga")) {
            caja.getChildren().add(barraDivisiones(c));
        }
        List<Map<String, Object>> equipos = l(E, "equipos");
        if (equipos.isEmpty()) {
            caja.getChildren().add(vacio("Todavía no hay equipos. Escriba un nombre arriba y pulse «Agregar»."));
            return caja;
        }
        if (!s(c, "resumenMovimientos").isEmpty()) {
            // Record of the season change: who went up and who went down.
            caja.getChildren().add(etiqueta("Ascensos y descensos de «" + s(l(c, "movimientos").get(0), "temporadaAnterior") + "»: "
                    + s(c, "resumenMovimientos"), "sutil"));
        }
        List<Map<String, Object>> divisiones = l(c, "divisiones");
        if (divisiones.size() <= 1) {
            FlowPane grid = new FlowPane(16, 16);
            for (int i = 0; i < equipos.size(); i++) {
                grid.getChildren().add(tarjetaEquipo(equipos.get(i), i, iniciado));
            }
            caja.getChildren().add(grid);
            return caja;
        }
        // League with divisions: one block per division (Liga A, Liga B...).
        for (Map<String, Object> d : divisiones) {
            List<Map<String, Object>> deDivision = equipos.stream().filter(e -> n(e, "division") == n(d, "indice")).toList();
            HBox titulo = new HBox(10, etiqueta(s(d, "nombre"), "h3"),
                    etiqueta(deDivision.size() == 1 ? "1 equipo" : deDivision.size() + " equipos", "sutil"));
            titulo.setAlignment(Pos.BASELINE_LEFT);
            FlowPane grid = new FlowPane(16, 16);
            for (Map<String, Object> e : deDivision) {
                grid.getChildren().add(tarjetaEquipo(e, equipos.indexOf(e), iniciado));
            }
            if (deDivision.isEmpty()) {
                grid.getChildren().add(etiqueta("Sin equipos en esta división.", "sutil"));
            }
            caja.getChildren().add(new VBox(10, titulo, grid));
        }
        return caja;
    }

    /** Builds the divisions bar (organizer, league format) to view, add and remove divisions before starting. */
    private Node barraDivisiones(Map<String, Object> c) {
        List<Map<String, Object>> divisiones = l(c, "divisiones");
        boolean bloqueada = b(c, "iniciado");
        String ayuda = divisiones.size() > 1
                ? "Cada división es una liga aparte; el campeón sale de la " + s(divisiones.get(0), "nombre") + "."
                + (n(c, "ascensos") > 0 ? " En la siguiente temporada suben y bajan " + n(c, "ascensos") + " por división." : "")
                : "Liga de una sola división. Agregue divisiones para tener Liga A, Liga B, Liga C…";
        if (bloqueada) {
            ayuda += " Ya inició: los cambios de división se hacen en la siguiente temporada.";
        }
        Label textoAyuda = etiqueta(ayuda, "sutil", "pequeno");
        textoAyuda.setWrapText(true);
        VBox textos = new VBox(2, etiqueta("Divisiones", "jugador-texto", "titulo-alineacion"), textoAyuda);
        HBox.setHgrow(textos, Priority.ALWAYS);
        HBox chips = new HBox(6);
        for (Map<String, Object> d : divisiones) {
            Label chip = etiqueta(s(d, "nombre") + " · " + n(d, "equipos"), "chip");
            // Long help text does not squash it letter by letter.
            chip.setMinWidth(Region.USE_PREF_SIZE);
            chips.getChildren().add(chip);
        }
        Button agregar = boton("+ Agregar división", "mini");
        agregar.setDisable(bloqueada || divisiones.size() >= n(c, "maximoDivisiones"));
        agregar.setOnAction(e -> accionDivision("division/agregar", mapa()));
        Button quitar = boton("Quitar la última", "mini", "fantasma");
        quitar.setDisable(bloqueada || divisiones.size() <= 1);
        quitar.setOnAction(e -> accionDivision("division/quitar", mapa()));
        HBox barra = new HBox(14, textos, chips, agregar, quitar);
        barra.setAlignment(Pos.CENTER_LEFT);
        barra.getStyleClass().addAll("vidrio", "barra-divisiones");
        return barra;
    }

    private void accionDivision(String ruta, Map<String, Object> cuerpo) {
        Map<String, Object> r = ejecutar(ruta, cuerpo);
        if (!b(r, "ok")) {
            dialogos.mensaje("Divisiones", s(r, "error"));
            return;
        }
        aviso(s(r, "mensaje").isEmpty() ? "Equipo movido de división." : s(r, "mensaje"));
    }

    /**
     * Draws a team's crest: the uploaded image or, without one, a crest with its initials.
     *
     * @param e      team as JSON
     * @param tamano size in pixels
     * @return the crest
     */
    static StackPane escudo(Map<String, Object> e, double tamano) {
        if (Fotos.escudo(s(e, "escudo"), tamano) instanceof StackPane imagen) {
            // The uploaded crest; without one (or if unreadable), the initials crest.
            return imagen;
        }
        String nombre = s(e, "nombre");
        Region forma = new Region();
        int tono = (n(e, "id") * 47) % 360;
        forma.setStyle("-fx-shape: 'M50 0 L100 14 L100 60 L50 100 L0 60 L0 14 Z'; -fx-background-color: linear-gradient(to bottom, hsb("
                + tono + ",72%,92%), hsb(" + tono + ",80%,42%));");
        forma.setPrefSize(tamano, tamano * 1.14);
        forma.setMaxSize(tamano, tamano * 1.14);
        Label iniciales = etiqueta(nombre.substring(0, Math.min(2, nombre.length())).toUpperCase(), "escudo-texto");
        StackPane s = new StackPane(forma, iniciales);
        s.setMinSize(tamano, tamano * 1.14);
        return s;
    }

    /** Labels the main button once the championship ended: a league or short tournament continues next season. */
    private static String textoTerminado(Map<String, Object> c) {
        return b(c, "puedeSiguiente") ? "Iniciar la siguiente temporada" : "Terminar e iniciar otro";
    }

    /** Finds the promotion or relegation the team started this season with, or null if it had none. */
    private Map<String, Object> movimientoDe(Map<String, Object> e) {
        return l(m(E, "campeonato"), "movimientos").stream().filter(x -> n(x, "equipo") == n(e, "id")).findFirst().orElse(null);
    }

    private Node tarjetaEquipo(Map<String, Object> e, int i, boolean iniciado) {
        Map<String, Object> dt = m(e, "dt");
        int jugadores = l(e, "jugadores").size();
        Label dtTexto = etiqueta("DT: " + (dt == null ? "Sin asignar" : s(dt, "nombre")) + " · " + (jugadores == 1 ? "1 jugador" : jugadores + " jugadores"), "sutil", "pequeno");
        dtTexto.setGraphic(icono(ICONO_PERSONA, "icono-mini"));
        Label estadioTexto = etiqueta(s(e, "estadio").isEmpty() ? "Sin estadio" : s(e, "estadio"), "sutil", "pequeno");
        estadioTexto.setGraphic(icono(ICONO_ESTADIO, "icono-mini"));
        HBox nombreFila = new HBox(8, etiqueta(s(e, "nombre"), "h3"));
        nombreFila.setAlignment(Pos.CENTER_LEFT);
        if (b(e, "retirado")) {
            nombreFila.getChildren().add(etiqueta("Retirado", "etiqueta", "etiqueta-retirado"));
        }
        Map<String, Object> movimiento = movimientoDe(e);
        if (movimiento != null) {
            Label marca = etiqueta(b(movimiento, "ascenso") ? "↑ Ascendió" : "↓ Descendió", "etiqueta",
                    b(movimiento, "ascenso") ? "etiqueta-jugado" : "etiqueta-retirado");
            Tooltip.install(marca, new Tooltip((b(movimiento, "ascenso") ? "Subió" : "Bajó") + " de la " + s(movimiento, "desde") + " a la "
                    + s(movimiento, "hasta") + ": terminó " + n(movimiento, "puesto") + "° en «" + s(movimiento, "temporadaAnterior") + "»."));
            nombreFila.getChildren().add(marca);
        }
        VBox datos = new VBox(4, nombreFila, dtTexto, estadioTexto);
        HBox.setHgrow(datos, Priority.ALWAYS);
        Button editar = boton("Editar", "mini");
        editar.setOnAction(ev -> dialogos.equipo(e));
        HBox botones = new HBox(8, espacio(), editar);
        // Before starting, the organizer moves the team to another division.
        List<Map<String, Object>> divisiones = l(m(E, "campeonato"), "divisiones");
        if (divisiones.size() > 1 && !iniciado && !b(e, "retirado")) {
            ComboBox<String> division = combo(divisiones.stream().map(d -> s(d, "nombre")).toList(), n(e, "division"),
                    elegida -> accionDivision("equipo/division", mapa("id", n(e, "id"), "division", elegida)));
            botones.getChildren().add(0, division);
        }
        soloAdmin(botones);
        if (!b(e, "retirado")) {
            Button quitar = boton(iniciado ? "Retirar" : "Eliminar", "mini", "peligro");
            quitar.setOnAction(ev -> quitarEquipo(e, iniciado));
            botones.getChildren().add(quitar);
        }
        StackPane escudoTarjeta = escudo(e, 54);
        if (puedeEditar() && !b(e, "retirado")) {
            // No extra button: the crest is clicked to upload, change or delete it.
            Fotos.tocable(escudoTarjeta, s(e, "escudo").isEmpty() ? "Subir el escudo de " + s(e, "nombre")
                    : "Cambiar o eliminar el escudo de " + s(e, "nombre"), () -> tocarEscudo(escudoTarjeta, e, null));
        }
        HBox fila = new HBox(14, escudoTarjeta, datos);
        fila.setAlignment(Pos.CENTER_LEFT);
        // Buttons always at the bottom, aligned across cards whether the text takes one or two lines.
        Region empuje = new Region();
        VBox.setVgrow(empuje, Priority.ALWAYS);
        VBox tarjeta = new VBox(10, fila, empuje, botones);
        tarjeta.setMinHeight(160);
        tarjeta.getStyleClass().addAll("vidrio", "tarjeta-equipo");
        if (b(e, "retirado")) {
            tarjeta.setOpacity(.5);
        }
        tarjeta.setPrefWidth(320);
        return tarjeta;
    }

    /**
     * Changes or deletes a team's stored crest, clicked on its card or in a match.
     *
     * @param ancla   clicked node
     * @param e       team as JSON
     * @param despues runs after a successful save (for example, to redraw the match detail), or {@code null}
     */
    void tocarEscudo(Node ancla, Map<String, Object> e, Runnable despues) {
        Fotos.tocar(ancla, !s(e, "escudo").isEmpty(), true,
                imagen -> cambiarImagen("equipo/escudo", mapa("id", n(e, "id"), "imagen", imagen), "Escudo", despues),
                error -> dialogos.mensaje("Escudo", error));
    }

    /**
     * Changes or deletes a player's stored photo, clicked in the line-up.
     *
     * @param ancla    clicked node
     * @param idEquipo team id
     * @param j        player as JSON
     * @param despues  runs after a successful save, or {@code null}
     */
    void tocarFotoJugador(Node ancla, int idEquipo, Map<String, Object> j, Runnable despues) {
        Fotos.tocar(ancla, !s(j, "foto").isEmpty(), false,
                imagen -> cambiarImagen("jugador/foto", mapa("equipo", idEquipo, "jugador", n(j, "id"), "imagen", imagen), "Foto del jugador", despues),
                error -> dialogos.mensaje("Foto del jugador", error));
    }

    private void cambiarImagen(String ruta, Map<String, Object> cuerpo, String titulo, Runnable despues) {
        Map<String, Object> r = ejecutar(ruta, cuerpo);
        if (!b(r, "ok")) {
            dialogos.mensaje(titulo, s(r, "error"));
            return;
        }
        aviso(s(r, "mensaje"));
        if (despues != null) {
            despues.run();
        }
    }

    private void quitarEquipo(Map<String, Object> e, boolean iniciado) {
        String texto = iniciado
                ? "¿Retirar al equipo «" + s(e, "nombre") + "»?\nSus partidos pendientes de la fase actual se darán por ganados 3-0 (W.O.) al rival."
                : "¿Eliminar el equipo «" + s(e, "nombre") + "»?";
        if (!dialogos.confirmar("Confirmar", texto, iniciado ? "Retirar" : "Eliminar")) {
            return;
        }
        Map<String, Object> r = ejecutar("equipo/quitar", mapa("id", n(e, "id")));
        if (b(r, "ok")) {
            aviso(s(r, "mensaje"));
        } else {
            dialogos.mensaje("Error", s(r, "error"));
        }
    }

    private ComboBox<String> combo(List<String> textos, int seleccion, java.util.function.IntConsumer alCambiar) {
        ComboBox<String> c = new ComboBox<>(FXCollections.observableArrayList(textos));
        c.getSelectionModel().select(Math.max(0, Math.min(seleccion, textos.size() - 1)));
        c.setMinWidth(Region.USE_PREF_SIZE);
        c.setOnAction(e -> alCambiar.accept(c.getSelectionModel().getSelectedIndex()));
        return c;
    }

    /**
     * Describes where a match belongs: phase, group or division, and round.
     *
     * @param p match as JSON
     * @return the context text
     */
    String contexto(Map<String, Object> p) {
        List<String> partes = new ArrayList<>();
        partes.add(s(l(E, "fases").get(n(p, "fase")), "nombre"));
        if (!s(p, "grupo").isEmpty()) {
            // «Liga B» in divisions.
            partes.add(s(p, "grupoNombre").isEmpty() ? "Grupo " + s(p, "grupo") : s(p, "grupoNombre"));
        }
        if (!s(p, "nombreRonda").isEmpty()) {
            partes.add(s(p, "nombreRonda"));
        }
        return String.join(" · ", partes);
    }

    private Node vistaPartidos() {
        List<Map<String, Object>> fases = l(E, "fases");
        List<Map<String, Object>> equipos = l(E, "equipos");
        List<String> textosFase = new ArrayList<>(List.of("Todas las fases"));
        fases.forEach(f -> textosFase.add(s(f, "nombre")));
        List<String> textosEquipo = new ArrayList<>(List.of("Todos los equipos"));
        equipos.forEach(e -> textosEquipo.add(s(e, "nombre")));
        String[] estados = {"todos", "pendientes", "jugados", "aplazados"};
        ComboBox<String> cFase = combo(textosFase, filtroFase + 1, i -> { filtroFase = i - 1; mostrarVista("partidos"); });
        ComboBox<String> cEstado = combo(List.of("Todos los estados", "Pendientes", "Jugados", "Aplazados / suspendidos"),
                List.of(estados).indexOf(filtroEstado), i -> { filtroEstado = estados[i]; mostrarVista("partidos"); });
        int indiceEquipo = 0;
        for (int i = 0; i < equipos.size(); i++) {
            if (n(equipos.get(i), "id") == filtroEquipo) {
                indiceEquipo = i + 1;
            }
        }
        ComboBox<String> cEquipo = combo(textosEquipo, indiceEquipo, i -> {
            filtroEquipo = i == 0 ? -1 : n(equipos.get(i - 1), "id");
            mostrarVista("partidos");
        });
        // Common filters (phase and team) and a state filter (only where matches of every state appear).
        java.util.function.Predicate<Map<String, Object>> faseYEquipo = p -> (filtroFase < 0 || n(p, "fase") == filtroFase)
                && (filtroEquipo < 0 || n(p, "local") == filtroEquipo || n(p, "visitante") == filtroEquipo);
        java.util.function.Predicate<Map<String, Object>> porEstado = p -> {
            boolean jugado = b(p, "jugado");
            String est = s(p, "estado");
            return filtroEstado.equals("todos") || (filtroEstado.equals("pendientes") && !jugado)
                    || (filtroEstado.equals("jugados") && jugado)
                    || (filtroEstado.equals("aplazados") && (est.equals("APLAZADO") || est.equals("SUSPENDIDO")));
        };
        List<Map<String, Object>> todos = l(E, "partidos");
        String sinFixture = "Todavía no hay partidos: registre los equipos en «Equipos» (mínimo 2, con 11 jugadores cada uno) y pulse «Iniciar campeonato». El programa arma el fixture solo.";
        boolean iniciado = b(m(E, "campeonato"), "iniciado");
        if (!puedeEditar()) {
            VBox caja = seccion("Partidos", "Calendario y resultados. Toque cualquier partido para ver la previa, el cara a cara, la racha y las alineaciones.",
                    cFase, cEstado, cEquipo);
            caja.getChildren().add(bloquesPartidos(todos.stream().filter(faseYEquipo.and(porEstado)).toList(), false,
                    iniciado ? "No hay partidos con estos filtros." : "Todavía no hay partidos: el calendario aparece cuando el organizador inicie el campeonato."));
            return caja;
        }
        // Organizer: two separate steps, as in Noticias. First the pre-match (before kick-off), then the result.
        VBox caja = seccion("Gestionar partidos", "Prepare cada partido en la «Previa» y, cuando se juegue, cargue lo ocurrido en «Registrar resultados».",
                cFase, cEquipo);
        List<Map<String, Object>> porJugar = todos.stream().filter(p -> !b(p, "jugado")).filter(faseYEquipo).toList();
        List<Map<String, Object>> resultados = todos.stream().filter(faseYEquipo.and(porEstado)).toList();
        VBox panelPrevia = panelPestana("Partidos del fixture que todavía no se juegan. Defina fecha, hora, sede, formación y XI titular de cada equipo.");
        if (iniciado && !b(m(E, "campeonato"), "terminado")) {
            // Automatic schedule: date, time and venue for every pending match at once (review item 18).
            Button programar = boton("Programar fechas", "primario", "mini");
            programar.setOnAction(e -> dialogos.programarFechas());
            panelPrevia.getChildren().add(programar);
        }
        panelPrevia.getChildren().add(bloquesPartidos(porJugar, true, !iniciado ? sinFixture
                : todos.stream().anyMatch(p -> !b(p, "jugado")) ? "No hay partidos por jugar con estos filtros." : "Todos los partidos ya se jugaron."));
        VBox panelResultados = panelPestana("Elija el partido que se jugó (o se está jugando) para cargar el marcador o el W.O., los goles, las tarjetas y los cambios.");
        HBox filtroResultados = new HBox(10, etiqueta("Mostrar", "sutil"), cEstado);
        filtroResultados.setAlignment(Pos.CENTER_LEFT);
        panelResultados.getChildren().addAll(filtroResultados, bloquesPartidos(resultados, false,
                iniciado ? "No hay partidos con estos filtros." : sinFixture));
        javafx.scene.control.Tab tabPrevia = new javafx.scene.control.Tab("Previa del partido (" + porJugar.size() + ")", panelPrevia);
        javafx.scene.control.Tab tabResultados = new javafx.scene.control.Tab("Registrar resultados", panelResultados);
        javafx.scene.control.TabPane pestanas = new javafx.scene.control.TabPane(tabPrevia, tabResultados);
        pestanas.setTabClosingPolicy(javafx.scene.control.TabPane.TabClosingPolicy.UNAVAILABLE);
        pestanas.getStyleClass().addAll("detalle-pestanas", "pestanas-noticias");
        pestanas.getSelectionModel().select(pestanaPartidos.equals("previa") ? tabPrevia : tabResultados);
        pestanas.getSelectionModel().selectedItemProperty().addListener((o, antes, ahora) ->
                pestanaPartidos = ahora == tabPrevia ? "previa" : "resultados");
        caja.getChildren().add(pestanas);
        return caja;
    }

    /** [REQ-07] Builds the fan-only view to rate players of matches with an open vote. */
    private Node vistaVotaciones() {
        VBox caja = seccion("Votaciones", "Califique del 1 al 10 a los jugadores de los partidos terminados antes de que cierre la votación.");
        caja.getChildren().add(votaciones.dibujar());
        return caja;
    }

    /** Builds a tab panel with its short explanation on top. */
    private static VBox panelPestana(String ayuda) {
        VBox panel = new VBox(14);
        panel.getStyleClass().add("detalle-panel");
        Label texto = etiqueta(ayuda, "sutil");
        texto.setWrapText(true);
        panel.getChildren().add(texto);
        return panel;
    }

    /** Builds match cards grouped by phase and round; with {@code previa} each card shows its pre-match progress. */
    private Node bloquesPartidos(List<Map<String, Object>> partidos, boolean previa, String vacia) {
        if (partidos.isEmpty()) {
            return vacio(vacia);
        }
        Map<String, List<Map<String, Object>>> bloques = new LinkedHashMap<>();
        partidos.forEach(p -> bloques.computeIfAbsent(contexto(p), k -> new ArrayList<>()).add(p));
        VBox caja = new VBox(12);
        bloques.forEach((tituloBloque, lista) -> {
            // One panel per round: a title bar and the matches in rows split by a thin line.
            Label barra = etiqueta(tituloBloque.toUpperCase(), "titulo-bloque");
            barra.setMaxWidth(Double.MAX_VALUE);
            VBox filas = new VBox();
            for (int i = 0; i < lista.size(); i++) {
                Node fila = tarjetaPartido(lista.get(i), previa);
                if (i == lista.size() - 1) {
                    fila.getStyleClass().add("ultima");
                }
                filas.getChildren().add(fila);
            }
            VBox bloque = new VBox(barra, filas);
            bloque.getStyleClass().add("bloque-ronda");
            caja.getChildren().add(bloque);
        });
        return caja;
    }

    /** Builds the pre-match chips: each team's formation and eleven («4-4-2 · XI 11/11» or «XI 3/11»). */
    private VBox fichasPrevia(Map<String, Object> p) {
        HBox fichas = new HBox(6);
        fichas.setAlignment(Pos.CENTER);
        String[][] lados = {{"local", "titularesLocal", "formacionLocal"}, {"visitante", "titularesVisitante", "formacionVisitante"}};
        boolean todoListo = true;
        for (String[] lado : lados) {
            int plantilla = (int) l(equipoPorId(n(p, lado[0])), "jugadores").stream().filter(j -> n(j, "id") > 0).count();
            int necesarios = Math.min(alphasport.service.ReglasPartido.TITULARES, plantilla);
            int elegidos = Datos.lista(p, lado[1]).size();
            boolean listo = necesarios > 0 && elegidos == necesarios;
            todoListo &= listo && !s(p, lado[2]).isEmpty();
            String formacion = s(p, lado[2]).isEmpty() ? "Sin formación" : s(p, lado[2]);
            Label ficha = etiqueta(formacion + " · XI " + elegidos + "/" + necesarios, "etiqueta",
                    listo ? "etiqueta-jugado" : "etiqueta-pendiente");
            // On a single line.
            ficha.setMinWidth(Region.USE_PREF_SIZE);
            fichas.getChildren().add(ficha);
        }
        VBox caja = new VBox(4, fichas, etiqueta(todoListo ? "Previa lista" : "Previa incompleta", "sutil", "pequeno"));
        caja.setAlignment(Pos.CENTER);
        return caja;
    }

    /**
     * Builds the colored label of a match state.
     *
     * @param estado state key, such as {@code JUGADO}
     * @return the label
     */
    static Label etiquetaEstado(String estado) {
        String texto = switch (estado) {
            case "JUGADO" -> "Jugado";
            case "EN_JUEGO" -> "● En juego";
            case "APLAZADO" -> "Aplazado";
            case "SUSPENDIDO" -> "Suspendido";
            default -> "Pendiente";
        };
        return etiqueta(texto, "etiqueta", "etiqueta-" + estado.toLowerCase());
    }

    /**
     * Tells whether a match has a score to show: played or being played.
     *
     * @param p match as JSON
     * @return {@code true} if it has a score
     */
    static boolean conMarcador(Map<String, Object> p) {
        return b(p, "jugado") || s(p, "estado").equals("EN_JUEGO");
    }

    /**
     * Summarizes a match's incidents as «2 cambios · 3 amarillas · 1 roja».
     *
     * @param p match as JSON
     * @return the summary, or {@code ""} if there are none
     */
    static String incidencias(Map<String, Object> p) {
        long rojas = l(p, "tarjetas").stream().filter(t -> s(t, "tipo").equals("ROJA")).count();
        long amarillas = l(p, "tarjetas").size() - rojas;
        int cambios = l(p, "cambios").size();
        List<String> partes = new ArrayList<>();
        if (cambios > 0) {
            partes.add(cambios == 1 ? "1 cambio" : cambios + " cambios");
        }
        if (amarillas > 0) {
            partes.add(amarillas == 1 ? "1 amarilla" : amarillas + " amarillas");
        }
        if (rojas > 0) {
            partes.add(rojas == 1 ? "1 roja" : rojas + " rojas");
        }
        return String.join(" · ", partes);
    }

    private Node tarjetaPartido(Map<String, Object> p, boolean previa) {
        boolean jugado = conMarcador(p);
        Label local = etiqueta(s(p, "localNombre"), "equipo-partido");
        Label visitante = etiqueta(s(p, "visitanteNombre"), "equipo-partido");
        if (n(p, "ganador") == n(p, "local")) {
            local.getStyleClass().add("ganador");
        }
        if (n(p, "ganador") == n(p, "visitante")) {
            visitante.getStyleClass().add("ganador");
        }
        HBox filaLocal = new HBox(8, escudoFila(n(p, "local"), s(p, "localNombre")), local);
        HBox filaVisitante = new HBox(8, escudoFila(n(p, "visitante"), s(p, "visitanteNombre")), visitante);
        filaLocal.setAlignment(Pos.CENTER_LEFT);
        filaVisitante.setAlignment(Pos.CENTER_LEFT);
        VBox equipos = new VBox(4, filaLocal, filaVisitante);
        // The date shows only when set, so «Por definir» is not repeated on every match.
        String fecha = s(p, "fecha").matches("\\d{4}-\\d{2}-\\d{2}") ? Datos.fecha(p) : "";
        VBox meta = new VBox(4);
        if (!fecha.isEmpty()) {
            meta.getChildren().add(etiqueta(fecha, "sutil", "pequeno"));
        }
        meta.getChildren().add(etiquetaEstado(s(p, "estado")));
        meta.setAlignment(Pos.CENTER_LEFT);
        meta.setMinWidth(150);
        meta.setPrefWidth(150);
        // Stacked score: each team's goals level with its name.
        VBox marcador = new VBox(4);
        if (jugado) {
            Label gl = etiqueta(String.valueOf(n(p, "gl")), "cifras"), gv = etiqueta(String.valueOf(n(p, "gv")), "cifras");
            if (s(p, "estado").equals("EN_JUEGO")) {
                gl.getStyleClass().add("en-vivo");
                gv.getStyleClass().add("en-vivo");
            }
            marcador.getChildren().addAll(gl, gv);
            if (b(p, "penales")) {
                marcador.getChildren().add(etiqueta(n(p, "pl") + "-" + n(p, "pv") + " pen", "penales-texto"));
            }
        } else {
            marcador.getChildren().add(etiqueta("VS", "vs"));
        }
        marcador.setAlignment(Pos.CENTER_RIGHT);
        marcador.setMinWidth(40);
        marcador.getStyleClass().add("resultado");
        VBox columna = new VBox(4, equipos);
        String obs = String.join(" · ", List.of(s(p, "sede"), s(p, "obs")).stream().filter(x -> !x.isEmpty()).toList());
        if (!obs.isEmpty()) {
            columna.getChildren().add(etiqueta(obs, "sutil", "pequeno"));
        }
        String resumen = jugado && !previa ? incidencias(p) : "";
        if (!resumen.isEmpty()) {
            Label inc = etiqueta(resumen, "sutil", "pequeno", "incidencias");
            inc.setMaxWidth(Double.MAX_VALUE);
            columna.getChildren().add(inc);
        }
        if (previa) {
            VBox fichas = fichasPrevia(p);
            fichas.setAlignment(Pos.CENTER_LEFT);
            ((HBox) fichas.getChildren().get(0)).setAlignment(Pos.CENTER_LEFT);
            columna.getChildren().add(fichas);
        }
        HBox.setHgrow(columna, Priority.ALWAYS);
        HBox tarjeta = new HBox(16, meta, columna, marcador);
        tarjeta.setAlignment(Pos.CENTER_LEFT);
        tarjeta.getStyleClass().add("partido");
        if (b(p, "jugado")) {
            tarjeta.getStyleClass().add("jugado");
        }
        if (s(p, "estado").equals("EN_JUEGO")) {
            tarjeta.getStyleClass().add("en-vivo");
        }
        tarjeta.setMaxWidth(Double.MAX_VALUE);
        tarjeta.setOnMouseClicked(e -> abrirPartido(p, previa));
        return tarjeta;
    }

    /** Builds the small crest beside the team name in a match row (its image or the initials). */
    private Node escudoFila(int id, String nombre) {
        Map<String, Object> e = equipoPorId(id);
        StackPane escudo = escudo(e != null ? e : mapa("id", id, "nombre", nombre), 16);
        escudo.getStyleClass().add("escudo-mini");
        return escudo;
    }

    /**
     * Lists what a match's pre-match is missing: each team's full eleven and formation, date and time, and venue.
     *
     * @param p match as JSON
     * @return the missing items, empty when the pre-match is complete
     */
    List<String> faltantesPrevia(Map<String, Object> p) {
        List<String> falta = new ArrayList<>();
        String[][] lados = {{"local", "localNombre", "titularesLocal", "formacionLocal"},
            {"visitante", "visitanteNombre", "titularesVisitante", "formacionVisitante"}};
        for (String[] lado : lados) {
            long plantilla = l(equipoPorId(n(p, lado[0])), "jugadores").stream().filter(j -> n(j, "id") > 0).count();
            int necesarios = (int) Math.min(alphasport.service.ReglasPartido.TITULARES, plantilla);
            if (necesarios > 0 && Datos.lista(p, lado[2]).size() != necesarios) {
                falta.add("el XI titular de " + s(p, lado[1]));
            }
        }
        for (String[] lado : lados) {
            if (s(p, lado[3]).isEmpty()) {
                falta.add("la formación de " + s(p, lado[1]));
            }
        }
        if (!s(p, "fecha").matches("\\d{4}-\\d{2}-\\d{2}") || s(p, "hora").isBlank()) {
            falta.add("la fecha y la hora");
        }
        if (s(p, "sede").isBlank()) {
            falta.add("la sede");
        }
        return falta;
    }

    /** Tells whether nothing of the pre-match is set: no eleven, formation or date. */
    private static boolean previaVacia(Map<String, Object> p) {
        return Datos.lista(p, "titularesLocal").isEmpty() && Datos.lista(p, "titularesVisitante").isEmpty()
                && s(p, "formacionLocal").isEmpty() && s(p, "formacionVisitante").isEmpty()
                && !s(p, "fecha").matches("\\d{4}-\\d{2}-\\d{2}");
    }

    /**
     * Joins items as «a, b y c».
     *
     * @param partes items to join
     * @return the joined text
     */
    static String enumerar(List<String> partes) {
        return partes.size() <= 1 ? String.join("", partes)
                : String.join(", ", partes.subList(0, partes.size() - 1)) + " y " + partes.get(partes.size() - 1);
    }

    /**
     * Opens «Registrar resultados» for a match. Without a score and with an incomplete pre-match it warns first:
     * «Ir a registrar previa» goes to the Previa tab with that match open; «Continuar de todas formas» opens the
     * result, where goals and cards use the team's whole squad. Closing the warning opens nothing.
     */
    private void abrirResultado(Map<String, Object> p) {
        List<String> falta = conMarcador(p) ? List.of() : faltantesPrevia(p);
        if (!falta.isEmpty()) {
            String texto = previaVacia(p)
                    ? "Aún no ha registrado la previa de este partido (alineaciones, formación y datos logísticos). "
                            + "¿Está seguro de que desea registrar el resultado directamente?"
                    : "La previa de este partido está incompleta: falta " + enumerar(falta) + ". "
                            + "¿Está seguro de que desea registrar el resultado directamente?";
            String eleccion = dialogos.elegir("Atención: previa sin registrar", texto, "Continuar de todas formas", "Ir a registrar previa");
            if (eleccion == null) {
                return;
            }
            if (eleccion.equals("si")) {
                // The view redraws already on the Previa tab.
                pestanaPartidos = "previa";
                mostrarVista("partidos");
                dialogos.partido(p, true);
                return;
            }
        }
        dialogos.partido(p, false);
    }

    /** Opens the pre-match or result editor for the organizer (by tab), or the match detail for a fan. */
    private void abrirPartido(Map<String, Object> p, boolean previa) {
        if (puedeEditar() && !previa) {
            abrirResultado(p);
        } else if (puedeEditar()) {
            dialogos.partido(p, true);
        } else {
            dialogos.detallePartido(p);
        }
    }

    /**
     * Builds a read-only table from JSON rows.
     *
     * @param filas    rows as JSON
     * @param columnas pairs of column title and row key
     * @return the table
     */
    static TableView<Map<String, Object>> tabla(List<Map<String, Object>> filas, String[][] columnas) {
        TableView<Map<String, Object>> t = new TableView<>(FXCollections.observableArrayList(filas));
        for (String[] col : columnas) {
            TableColumn<Map<String, Object>, String> c = new TableColumn<>(col[0]);
            c.setCellValueFactory(d -> new SimpleStringProperty(col[1].equals("#")
                    ? String.valueOf(t.getItems().indexOf(d.getValue()) + 1) : s(d.getValue(), col[1])));
            c.setSortable(false);
            if (col.length > 2) {
                c.getStyleClass().add("num");
                c.setPrefWidth(Double.parseDouble(col[2]));
            }
            if (col[1].equals("pts") || col[1].equals("#")) {
                c.getStyleClass().add(col[1].equals("pts") ? "puntos" : "posicion");
            }
            t.getColumns().add(c);
        }
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        t.setPlaceholder(etiqueta("Sin datos.", "sutil"));
        t.setFixedCellSize(40);
        t.prefHeightProperty().bind(t.fixedCellSizeProperty().multiply(Math.max(filas.size(), 3)).add(72));
        return t;
    }

    static final String[][] COLUMNAS_TABLA = {{"#", "#", "50"}, {"Equipo", "nombre"}, {"PJ", "pj", "60"}, {"G", "g", "55"},
        {"E", "e", "55"}, {"P", "p", "55"}, {"GF", "gf", "60"}, {"GC", "gc", "60"}, {"DG", "dg", "60"}, {"TA", "ta", "55"},
        {"TR", "tr", "55"}, {"Pts", "pts", "65"}};

    private Node vistaPosiciones() {
        List<Map<String, Object>> tablas = l(E, "tablas");
        tablaElegida = Math.min(tablaElegida, tablas.size() - 1);
        ComboBox<String> selector = combo(tablas.stream().map(t -> s(t, "texto")).toList(), tablaElegida,
                i -> { tablaElegida = i; mostrarVista("posiciones"); });
        VBox caja = seccion("Tabla de posiciones", null, selector);
        Map<String, Object> t = tablas.get(Math.max(0, tablaElegida));
        int directos = n(t, "directos");
        int repechaje = n(t, "repechaje");
        // League with divisions: the last ones go down.
        int descenso = n(t, "descenso");
        int totalFilas = l(t, "filas").size();
        TableView<Map<String, Object>> tabla = tabla(l(t, "filas"), COLUMNAS_TABLA);
        tabla.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(Map<String, Object> fila, boolean vacia) {
                super.updateItem(fila, vacia);
                getStyleClass().removeAll("clasifica", "repechaje", "lider", "desciende");
                if (!vacia && fila != null) {
                    int i = getIndex();
                    if (descenso > 0 && i >= totalFilas - descenso) {
                        getStyleClass().add("desciende");
                    }
                    // The leader sits under a gold spotlight once any match is played.
                    if (i == 0 && n(fila, "pj") > 0) {
                        getStyleClass().add("lider");
                    }
                    if (i < directos) {
                        getStyleClass().add("clasifica");
                    } else if (i < directos + repechaje) {
                        getStyleClass().add("repechaje");
                    }
                }
            }
        });
        String leyenda = s(E, "leyenda") + (directos > 0 ? (b(t, "division") ? " Azul: asciende." : " Azul: clasifica.") : "")
                + (descenso > 0 ? " Rojo: desciende." : "") + (repechaje > 0 ? " Ámbar: repechaje." : "")
                + (!l(t, "filas").isEmpty() && n(l(t, "filas").get(0), "pj") > 0 ? " Ámbar: líder." : "");
        caja.getChildren().addAll(tabla, etiqueta(leyenda, "sutil", "pequeno"));
        return caja;
    }

    private Node vistaLlaves() {
        VBox caja = seccion("Llaves", null);
        Map<String, Object> c = m(E, "campeonato");
        if (b(c, "terminado")) {
            HBox campeon = new HBox(18, Dialogos.trofeo(0.5), new VBox(2, etiqueta(s(c, "campeonNombre"), "campeon-nombre"), etiqueta("Campeón del torneo", "campeon-sub")));
            campeon.setAlignment(Pos.CENTER_LEFT);
            campeon.getStyleClass().add("campeon-caja");
            caja.getChildren().add(campeon);
        }
        List<Map<String, Object>> llaves = l(E, "llaves");
        if (llaves.isEmpty()) {
            caja.getChildren().add(vacio("Todavía no hay llaves de eliminación. Aparecen aquí cuando el campeonato llega a una fase de eliminación directa."));
        }
        for (Map<String, Object> ll : llaves) {
            VBox fase = new VBox(10, etiqueta(s(ll, "nombre"), "h3"));
            for (Map<String, Object> sec : l(ll, "secciones")) {
                if (!s(sec, "titulo").isEmpty()) {
                    fase.getChildren().add(etiqueta(s(sec, "titulo"), "sutil"));
                }
                HBox columnas = new HBox(36);
                for (Map<String, Object> col : l(sec, "columnas")) {
                    VBox columna = new VBox(14, etiqueta(s(col, "nombre").toUpperCase(), "titulo-ronda"));
                    columna.setAlignment(Pos.CENTER);
                    columna.setPrefWidth(230);
                    for (Object cruce : Datos.lista(col, "cruces")) {
                        VBox caja2 = new VBox();
                        caja2.getStyleClass().add("cruce");
                        for (Object o : (List<?>) cruce) {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> lado = (Map<String, Object>) o;
                            HBox fila = new HBox(10, etiqueta(s(lado, "nombre"), "lado-nombre"), espacio(), etiqueta(s(lado, "goles"), "lado-goles"));
                            fila.getStyleClass().add("lado");
                            if (b(lado, "gana")) {
                                fila.getStyleClass().add("gana");
                            }
                            caja2.getChildren().add(fila);
                        }
                        columna.getChildren().add(caja2);
                    }
                    columnas.getChildren().add(columna);
                }
                ScrollPane desplazable = new ScrollPane(columnas);
                desplazable.getStyleClass().add("desplazable");
                desplazable.setFitToHeight(true);
                fase.getChildren().add(desplazable);
            }
            Map<String, Object> vivos = m(ll, "vivos");
            if (vivos != null) {
                fase.getChildren().addAll(
                        etiqueta("Llave de ganadores (0 derrotas): " + unir(Datos.lista(vivos, "ganadores")), "sutil"),
                        etiqueta("Llave de perdedores (1 derrota): " + unir(Datos.lista(vivos, "perdedores")), "sutil"));
            }
            fase.getStyleClass().addAll("vidrio", "llave-fase");
            caja.getChildren().add(fase);
        }
        return caja;
    }

    private static String unir(List<Object> nombres) {
        return nombres.isEmpty() ? "—" : String.join(", ", nombres.stream().map(String::valueOf).toList());
    }
    
    private Node vistaEstadisticas() {
        Map<String, Object> est = m(E, "estadisticas");
        String ayuda = puedeEditar()
                ? "Datos de todo el campeonato. Toque un gol o una tarjeta de los registros para abrir su partido y corregirlo."
                : "Datos de todo el campeonato. Las estadísticas de cada partido están en su detalle: tóquelo en Partidos.";
        VBox caja = seccion("Estadísticas del campeonato", ayuda);
        javafx.scene.control.TabPane pestanas = new javafx.scene.control.TabPane(
                new javafx.scene.control.Tab("Goleadores", goleadores(est)),
                new javafx.scene.control.Tab("Asistencias", asistencias(est)),
                new javafx.scene.control.Tab("Valla menos vencida", valla(est)),
                new javafx.scene.control.Tab("Juego limpio", juegoLimpio(est)));
        pestanas.setTabClosingPolicy(javafx.scene.control.TabPane.TabClosingPolicy.UNAVAILABLE);
        pestanas.getStyleClass().add("detalle-pestanas");
        pestanas.getSelectionModel().select(pestanaEstadisticas);
        pestanas.getSelectionModel().selectedIndexProperty().addListener((o, antes, ahora) -> pestanaEstadisticas = ahora.intValue());
        caja.getChildren().add(pestanas);
        return caja;
    }

    private static VBox panelEstadistica() {
        VBox v = new VBox(14);
        v.getStyleClass().add("detalle-panel");
        return v;
    }

    private Node goleadores(Map<String, Object> est) {
        VBox v = panelEstadistica();
        List<Map<String, Object>> filas = l(est, "goleadores").stream().map(this::filaJugador).toList();
        TableView<Map<String, Object>> tabla = tabla(filas, new String[][]{{"#", "#", "50"}, {"Jugador", "jugador"},
            {"Equipo", "equipoNombre"}, {"Goles", "goles", "80"}, {"Asist.", "asistencias", "80"}});
        tabla.setPlaceholder(etiqueta("Todavía no hay goles con autor. Se registran al editar un partido jugado.", "sutil"));
        v.getChildren().add(tabla);
        int sinAutor = n(est, "golesSinAutor");
        if (sinAutor > 0) {
            v.getChildren().add(etiqueta((sinAutor == 1 ? "1 gol del marcador todavía no tiene" : sinAutor + " goles del marcador todavía no tienen")
                    + " autor registrado" + (puedeEditar() ? ": regístrelos en el editor del partido." : "."), "sutil", "pequeno"));
        }
        // Audit log (organizer only): each goal with its match; clicking it opens the editor.
        // Fans do not need it: they see each match's goals in the detail, «Resumen» tab.
        if (!puedeEditar()) {
            return v;
        }
        List<Map<String, Object>> goles = new ArrayList<>();
        for (Map<String, Object> g : l(est, "goles")) {
            goles.add(mapa("idPartido", n(g, "partido"),
                    "partido", s(g, "partidoTexto") + (s(g, "ronda").isEmpty() ? "" : "  (" + s(g, "ronda") + ")"),
                    "minuto", n(g, "minuto") > 0 ? n(g, "minuto") + "′" : "–", "equipo", s(g, "equipoNombre"),
                    "gol", "#" + n(g, "autorDorsal") + " " + s(g, "autorNombre") + (b(g, "enContra") ? " (en contra)" : ""),
                    "asistencia", n(g, "asistente") == 0 ? "—" : "#" + n(g, "asistenteDorsal") + " " + s(g, "asistenteNombre")));
        }
        TableView<Map<String, Object>> registro = tabla(goles, new String[][]{{"Partido", "partido"}, {"Min.", "minuto", "70"},
            {"Equipo", "equipo"}, {"Gol", "gol"}, {"Asistencia", "asistencia"}});
        registro.setPlaceholder(etiqueta("Sin goles registrados.", "sutil"));
        abrirAlTocar(registro);
        v.getChildren().addAll(etiqueta("Registro de goles", "h3"), registro);
        return v;
    }

    private Node asistencias(Map<String, Object> est) {
        VBox v = panelEstadistica();
        List<Map<String, Object>> filas = l(est, "asistidores").stream().map(this::filaJugador).toList();
        TableView<Map<String, Object>> tabla = tabla(filas, new String[][]{{"#", "#", "50"}, {"Jugador", "jugador"},
            {"Equipo", "equipoNombre"}, {"Asistencias", "asistencias", "110"}, {"Goles", "goles", "80"}});
        tabla.setPlaceholder(etiqueta("Todavía no hay asistencias registradas. Se anotan junto con cada gol.", "sutil"));
        v.getChildren().add(tabla);
        return v;
    }

    private Map<String, Object> filaJugador(Map<String, Object> f) {
        return mapa("jugador", "#" + n(f, "dorsal") + " " + s(f, "nombre"), "equipoNombre", s(f, "equipoNombre"),
                "goles", n(f, "goles"), "asistencias", n(f, "asistencias"));
    }

    private Node valla(Map<String, Object> est) {
        VBox v = panelEstadistica();
        TableView<Map<String, Object>> tabla = tabla(l(est, "valla"), new String[][]{{"#", "#", "50"}, {"Equipo", "nombre"},
            {"PJ", "pj", "70"}, {"Goles recibidos", "gc", "140"}, {"Por partido", "promedio", "120"}, {"Vallas invictas", "invictas", "140"}});
        tabla.setPlaceholder(etiqueta("Todavía no hay partidos jugados.", "sutil"));
        v.getChildren().addAll(tabla, etiqueta("Orden: menos goles recibidos por partido; luego menos goles en total y más vallas invictas.", "sutil", "pequeno"));
        return v;
    }

    private Node juegoLimpio(Map<String, Object> est) {
        VBox v = panelEstadistica();
        TableView<Map<String, Object>> tabla = tabla(l(est, "fairPlay"), new String[][]{{"#", "#", "50"}, {"Equipo", "nombre"},
            {"PJ", "pj", "70"}, {"Amarillas", "ta", "100"}, {"Rojas", "tr", "80"}, {"Puntos", "puntos", "90"}, {"Por partido", "promedio", "120"}});
        tabla.setPlaceholder(etiqueta("Todavía no hay partidos jugados.", "sutil"));
        v.getChildren().addAll(tabla, etiqueta("Amarilla = 1 punto, roja = 3. Gana el que tenga menos puntos por partido.", "sutil", "pequeno"));

        // Cards and accumulated suspensions, also for auditing: clicking one opens its match.
        Map<String, Object> sanciones = m(E, "sanciones");
        String[] filtros = {"todas", "rojas", "pendientes"};
        ComboBox<String> filtro = combo(List.of("Todas las tarjetas", "Solo rojas", "Suspensiones vigentes"),
                List.of(filtros).indexOf(filtroSanciones), i -> { filtroSanciones = filtros[i]; mostrarVista("sanciones"); });
        VBox textos = new VBox(2, etiqueta("Tarjetas y sanciones", "h3"), etiqueta(s(sanciones, "resumen"), "sutil", "pequeno"));
        HBox.setHgrow(textos, Priority.ALWAYS);
        HBox cabecera = new HBox(10, textos, filtro);
        cabecera.setAlignment(Pos.CENTER_LEFT);
        List<Map<String, Object>> filas = new ArrayList<>();
        for (Map<String, Object> r : l(sanciones, "registros")) {
            boolean roja = s(r, "tipo").equals("ROJA");
            if (filtroSanciones.equals("rojas") && !roja || filtroSanciones.equals("pendientes") && n(r, "pendientes") == 0) {
                continue;
            }
            filas.add(mapa("idPartido", n(r, "idPartido"), "partido", s(r, "partido") + "  (" + s(r, "ronda") + ")", "fecha", Datos.fecha(r),
                    "equipo", s(r, "equipo"), "jugador", "#" + n(r, "dorsal") + " " + s(r, "jugador"), "tarjeta", roja ? "Roja" : "Amarilla",
                    "fechas", roja ? String.valueOf(n(r, "fechas")) : "—",
                    "estado", !roja ? "—" : n(r, "pendientes") == 1 ? "Falta 1 fecha" : n(r, "pendientes") > 1 ? "Faltan " + n(r, "pendientes") + " fechas" : "Cumplida"));
        }
        TableView<Map<String, Object>> registro = tabla(filas, new String[][]{{"Partido", "partido"}, {"Fecha", "fecha"},
            {"Equipo", "equipo"}, {"Jugador", "jugador"}, {"Tarjeta", "tarjeta"}, {"Fechas", "fechas", "80"}, {"Estado", "estado"}});
        registro.setPlaceholder(etiqueta("No hay tarjetas registradas. Se agregan al editar un partido.", "sutil"));
        abrirAlTocar(registro);
        v.getChildren().addAll(cabecera, registro);
        return v;
    }

    /** Opens the match of a clicked row with «idPartido»: editor for the organizer, detail for a fan. */
    private void abrirAlTocar(TableView<Map<String, Object>> tabla) {
        tabla.setRowFactory(tv -> {
            TableRow<Map<String, Object>> fila = new TableRow<>();
            fila.setOnMouseClicked(e -> {
                if (!fila.isEmpty() && fila.getItem() != null) {
                    l(E, "partidos").stream().filter(p -> n(p, "id") == n(fila.getItem(), "idPartido")).findFirst()
                            // Played: its result; unplayed: its pre-match.
                            .ifPresent(p -> abrirPartido(p, !conMarcador(p)));
                }
            });
            fila.getStyleClass().add("fila-clicable");
            return fila;
        });
    }

    /**
     * Builds the news view. Organizer: creates, edits and deletes news and moderates fan proposals. Fan: reads,
     * comments and proposes news, which stay pending.
     */
    private Node vistaNoticias() {
        Map<String, Object> datos;
        try {
            datos = m(api.consultar("noticias"), "noticias");
        } catch (RuntimeException e) {
            return vacio("No se pudieron cargar las noticias. " + alphasport.ui.MensajeUsuario.de(e));
        }
        boolean admin = puedeEditar();
        Button nueva = boton(admin ? "+ Nueva noticia" : "Proponer una noticia", "primario");
        nueva.setOnAction(e -> dialogos.noticia(null, !admin));
        VBox caja = seccion("Noticias", admin
                ? "Lo que publique aquí lo ven todas las personas que siguen «" + (b(E, "hay") ? s(m(E, "campeonato"), "nombre") : "este campeonato") + "»: cualquier aficionado que lo elija "
                        + "en «Campeonatos activos». No hay que registrar a nadie. También aprueba o rechaza lo que proponen los aficionados."
                : "Noticias de «" + (b(E, "hay") ? s(m(E, "campeonato"), "nombre") : "este campeonato") + "». Si propone una, el organizador la revisa antes de publicarla; después la ven "
                        + "todos los que siguen este campeonato. Las de otro campeonato se ven al elegirlo en «Campeonatos activos».", nueva);
        List<Map<String, Object>> publicadas = l(datos, "publicadas");
        if (!admin) {
            // Fan: only the public feed (approved = true).
            if (publicadas.isEmpty()) {
                caja.getChildren().add(vacio("Todavía no hay noticias publicadas. ¡Proponga la primera!"));
            }
            for (Map<String, Object> nt : publicadas) {
                caja.getChildren().add(tarjetaNoticia(nt, false));
            }
            return caja;
        }
        // Organizer: two separate tabs so pending moderation never mixes with published news.
        List<Map<String, Object>> pendientes = l(datos, "pendientes");
        if (pestanaNoticias == null) {
            // On entry: whatever needs attention.
            pestanaNoticias = pendientes.isEmpty() ? "publicadas" : "pendientes";
        }
        javafx.scene.control.Tab tabPendientes = new javafx.scene.control.Tab("Pendientes por aprobar (" + pendientes.size() + ")",
                listaNoticias(pendientes, true, "Aportes enviados por los visitantes. Nadie los ve hasta que usted los apruebe.",
                        "No hay aportes de visitantes por revisar."));
        javafx.scene.control.Tab tabPublicadas = new javafx.scene.control.Tab("Publicadas y oficiales (" + publicadas.size() + ")",
                listaNoticias(publicadas, false, "Lo que ven los visitantes: las noticias oficiales y los aportes ya aprobados.",
                        "Todavía no hay noticias publicadas. Use «+ Nueva noticia» para crear la primera."));
        if (!pendientes.isEmpty()) {
            tabPendientes.getStyleClass().add("pestana-con-pendientes");
        }
        javafx.scene.control.TabPane pestanas = new javafx.scene.control.TabPane(tabPendientes, tabPublicadas);
        pestanas.setTabClosingPolicy(javafx.scene.control.TabPane.TabClosingPolicy.UNAVAILABLE);
        pestanas.getStyleClass().addAll("detalle-pestanas", "pestanas-noticias");
        pestanas.getSelectionModel().select(pestanaNoticias.equals("pendientes") ? tabPendientes : tabPublicadas);
        pestanas.getSelectionModel().selectedItemProperty().addListener((o, antes, ahora) ->
                pestanaNoticias = ahora == tabPendientes ? "pendientes" : "publicadas");
        caja.getChildren().add(pestanas);
        return caja;
    }

    /** Builds an organizer news tab: short explanation and the cards, or a notice when empty. */
    private Node listaNoticias(List<Map<String, Object>> noticias, boolean pendientes, String ayuda, String vacia) {
        VBox lista = new VBox(14);
        lista.getStyleClass().add("detalle-panel");
        Label texto = etiqueta(ayuda, "sutil");
        texto.setWrapText(true);
        lista.getChildren().add(texto);
        if (noticias.isEmpty()) {
            lista.getChildren().add(vacio(vacia));
        }
        for (Map<String, Object> nt : noticias) {
            lista.getChildren().add(tarjetaNoticia(nt, pendientes));
        }
        return lista;
    }

    /**
     * Loads a news photo through the API, which honors permissions and works with any repository.
     *
     * @param nombre image name
     * @return the image, or {@code null} if there is none
     */
    javafx.scene.image.Image fotoNoticia(String nombre) {
        if (nombre == null || nombre.isEmpty()) {
            return null;
        }
        try {
            byte[] bytes = api.imagenNoticia(nombre);
            javafx.scene.image.Image foto = bytes == null ? null : new javafx.scene.image.Image(new java.io.ByteArrayInputStream(bytes));
            return foto == null || foto.isError() ? null : foto;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Builds a photo with rounded corners at a fixed size, computed once from the image dimensions.
     * <p>
     * The clip must not be bound to {@code boundsInLocal}: a node's bounds already include its clip, so both would
     * recompute each other until a {@code StackOverflowError} froze the window. There is no binding here.
     *
     * @param foto        image
     * @param anchoMaximo maximum width
     * @param altoMaximo  maximum height
     * @return the clipped image view
     */
    static javafx.scene.image.ImageView fotoRedondeada(javafx.scene.image.Image foto, double anchoMaximo, double altoMaximo) {
        double ancho = foto.getWidth() > 0 ? foto.getWidth() : anchoMaximo;
        double alto = foto.getHeight() > 0 ? foto.getHeight() : altoMaximo;
        // Fits the box without distortion.
        double escala = Math.min(anchoMaximo / ancho, altoMaximo / alto);
        double w = Math.round(ancho * escala), h = Math.round(alto * escala);
        javafx.scene.image.ImageView vista = new javafx.scene.image.ImageView(foto);
        vista.setFitWidth(w);
        vista.setFitHeight(h);
        vista.setPreserveRatio(true);
        vista.setSmooth(true);
        // Fixed size, no binding.
        javafx.scene.shape.Rectangle recorte = new javafx.scene.shape.Rectangle(w, h);
        recorte.setArcWidth(24);
        recorte.setArcHeight(24);
        vista.setClip(recorte);
        return vista;
    }

    private Node tarjetaNoticia(Map<String, Object> nt, boolean pendiente) {
        boolean admin = puedeEditar();
        int id = n(nt, "id");
        Label titulo = etiqueta(s(nt, "titulo"), "h3");
        titulo.setWrapText(true);
        HBox meta = new HBox(8, etiqueta("Por " + s(nt, "autor") + " · " + s(nt, "fecha"), "sutil", "pequeno"));
        meta.setAlignment(Pos.CENTER_LEFT);
        if (pendiente) {
            meta.getChildren().add(etiqueta("Pendiente de aprobación", "etiqueta", "etiqueta-pendiente"));
        } else if (b(nt, "deVisitante")) {
            meta.getChildren().add(etiqueta(admin ? "Aporte de visitante · aprobado" : "Aporte de visitante", "chip"));
        } else if (admin) {
            meta.getChildren().add(etiqueta("Oficial", "chip"));
        }
        Label cuerpo = etiqueta(s(nt, "cuerpo"), "noticia-cuerpo");
        cuerpo.setWrapText(true);
        VBox textos = new VBox(6, titulo, meta, cuerpo);
        HBox.setHgrow(textos, Priority.ALWAYS);
        HBox arriba = new HBox(18);
        javafx.scene.image.Image foto = fotoNoticia(s(nt, "imagen"));
        if (foto != null) {
            arriba.getChildren().add(fotoRedondeada(foto, 260, 360));
        }
        arriba.getChildren().add(textos);
        VBox tarjeta = new VBox(14, arriba);

        HBox acciones = new HBox(8);
        acciones.setAlignment(Pos.CENTER_LEFT);
        if (admin && pendiente) {
            Button aprobar = boton("Aprobar", "primario", "mini");
            aprobar.setOnAction(e -> accionNoticia("noticia/aprobar", mapa("id", id)));
            Button rechazar = boton("Rechazar y eliminar", "peligro", "mini");
            rechazar.setOnAction(e -> {
                if (dialogos.confirmar("Rechazar propuesta", "¿Rechazar «" + s(nt, "titulo") + "»? Se borra la propuesta y su foto.", "Rechazar")) {
                    accionNoticia("noticia/eliminar", mapa("id", id, "rechazo", true));
                }
            });
            Button editar = boton("Editar antes de publicar", "fantasma", "mini");
            editar.setOnAction(e -> dialogos.noticia(nt, false));
            acciones.getChildren().addAll(aprobar, rechazar, editar);
        } else if (admin) {
            Button editar = boton("Editar", "fantasma", "mini");
            editar.setOnAction(e -> dialogos.noticia(nt, false));
            Button eliminar = boton("Eliminar", "peligro", "mini");
            eliminar.setOnAction(e -> {
                if (dialogos.confirmar("Eliminar noticia", "¿Eliminar «" + s(nt, "titulo") + "» con su foto y sus comentarios?", "Eliminar")) {
                    accionNoticia("noticia/eliminar", mapa("id", id));
                }
            });
            acciones.getChildren().addAll(editar, eliminar);
        }
        if (!acciones.getChildren().isEmpty()) {
            tarjeta.getChildren().add(acciones);
        }
        if (!pendiente) {
            tarjeta.getChildren().add(comentarios(nt));
        }
        tarjeta.getStyleClass().addAll("vidrio", "tarjeta-noticia");
        return tarjeta;
    }

    /** Builds a published news item's comments and the comment form; the service filters obscene words. */
    private Node comentarios(Map<String, Object> nt) {
        List<Map<String, Object>> lista = l(nt, "comentarios");
        VBox caja = new VBox(8, etiqueta("Comentarios (" + lista.size() + ")", "jugador-texto", "titulo-alineacion"));
        for (Map<String, Object> c : lista) {
            Label texto = etiqueta(s(c, "texto"), "jugador-texto");
            texto.setWrapText(true);
            VBox contenido = new VBox(2, etiqueta(s(c, "autor") + " · " + s(c, "fecha"), "sutil", "pequeno"), texto);
            HBox.setHgrow(contenido, Priority.ALWAYS);
            HBox fila = new HBox(10, contenido);
            if (puedeEditar()) {
                Button quitar = boton("Quitar", "mini", "peligro");
                quitar.setOnAction(e -> accionNoticia("comentario/eliminar", mapa("noticia", n(nt, "id"), "id", n(c, "id"))));
                fila.getChildren().add(quitar);
            }
            fila.setAlignment(Pos.CENTER_LEFT);
            fila.getStyleClass().add("fila-lista");
            caja.getChildren().add(fila);
        }
        TextField autor = new TextField();
        autor.setPromptText(puedeEditar() ? "Administración" : "Su nombre (opcional)");
        autor.setPrefWidth(170);
        TextField texto = new TextField();
        texto.setPromptText("Escriba un comentario…");
        HBox.setHgrow(texto, Priority.ALWAYS);
        Button comentar = boton("Comentar");
        Runnable enviar = () -> {
            if (texto.getText().isBlank()) {
                texto.requestFocus();
                return;
            }
            String nombre = autor.getText().isBlank() && puedeEditar() ? "Administración" : autor.getText();
            accionNoticia("noticia/comentar", mapa("id", n(nt, "id"), "autor", nombre, "texto", texto.getText()));
        };
        comentar.setOnAction(e -> enviar.run());
        texto.setOnAction(e -> enviar.run());
        HBox formulario = new HBox(8, autor, texto, comentar);
        formulario.setAlignment(Pos.CENTER_LEFT);
        caja.getChildren().add(formulario);
        return caja;
    }

    /**
     * Runs a news action and reports its result.
     *
     * @param ruta   route path
     * @param cuerpo JSON body
     */
    void accionNoticia(String ruta, Map<String, Object> cuerpo) {
        Map<String, Object> r = ejecutar(ruta, cuerpo);
        if (b(r, "ok")) {
            aviso(s(r, "mensaje"));
        } else {
            dialogos.mensaje("Noticias", s(r, "error"));
        }
    }

    private Node vistaReglas() {
        Map<String, Object> c = m(E, "campeonato");
        VBox formato = new VBox(10, etiqueta(s(c, "formatoNombre"), "h3"),
                etiqueta(s(c, "formatoDescripcion"), "sutil"));
        for (Object regla : Datos.lista(c, "reglas")) {
            formato.getChildren().add(etiqueta("•  " + regla, "regla"));
        }
        formato.getStyleClass().addAll("vidrio", "tarjeta");
        Dialogos.EditorCriterios editor = new Dialogos.EditorCriterios(this);
        editor.poner(Datos.lista(c, "criterios").stream().map(String::valueOf).toList());
        Button aplicar = boton("Aplicar criterios");
        aplicar.setOnAction(e -> {
            if (l(E, "fases").size() > 1 && !dialogos.confirmar("Confirmar",
                    "Las tablas se recalcularán con el nuevo orden, pero las fases que ya se generaron no cambian. ¿Aplicar de todas formas?", "Aplicar")) {
                return;
            }
            Map<String, Object> r = ejecutar("criterios", mapa("criterios", editor.obtener()));
            if (b(r, "ok")) {
                aviso("Criterios de desempate actualizados.");
            } else {
                dialogos.mensaje("Error", s(r, "error"));
            }
        });
        editor.setDisable(!puedeEditar());
        soloAdmin(aplicar);
        VBox criterios = new VBox(10, etiqueta("Criterios de desempate", "h3"), etiqueta("Se aplican en este orden cuando dos equipos empatan en puntos.", "sutil"), editor, aplicar);
        criterios.getStyleClass().addAll("vidrio", "tarjeta");
        HBox.setHgrow(formato, Priority.ALWAYS);
        HBox.setHgrow(criterios, Priority.ALWAYS);
        formato.setPrefWidth(420);
        criterios.setPrefWidth(420);
        VBox caja = seccion("Reglas del campeonato", null);
        caja.getChildren().add(new HBox(18, formato, criterios));
        return caja;
    }

    /**
     * Returns the description of a tiebreaker from the catalog.
     *
     * @param clave tiebreaker key
     * @return the description, or the key if unknown
     */
    String nombreCriterio(String clave) {
        for (Map<String, Object> c : l(catalogo, "criterios")) {
            if (s(c, "clave").equals(clave)) {
                return s(c, "texto");
            }
        }
        return clave;
    }

    /**
     * Finds a team of the current state by id.
     *
     * @param id team id
     * @return the team as JSON, or {@code null} if not found
     */
    Map<String, Object> equipoPorId(int id) {
        return l(E, "equipos").stream().filter(e -> n(e, "id") == id).findFirst().orElse(null);
    }
}
