package alphasport.ui.escritorio;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

/**
 * Player photos (ID style, 3:4) and crests on the desktop. Stored images are requested from
 * {@link alphasport.ui.ApiControlador} by name, honoring the session, and cached; newly chosen ones travel as a
 * data URL and the service crops and stores them on submit. Without a photo the «NN» person is drawn.
 */
final class Fotos {

    /** Same limit the service accepts; it rejects anything larger with its own message. */
    static final int MAXIMO_BYTES = alphasport.service.NoticiasService.MAXIMO_IMAGEN;

    private static final Map<String, Image> GUARDADAS = new HashMap<>();
    private static Aplicacion app;

    private Fotos() {
    }

    /**
     * Sets the application whose controller serves the stored images.
     *
     * @param aplicacion desktop application
     */
    static void usar(Aplicacion aplicacion) {
        app = aplicacion;
    }

    /**
     * Returns the stored crest of a team.
     *
     * @param idEquipo team id
     * @return the crest name, or {@code ""} if it has none
     */
    static String escudoDe(int idEquipo) {
        return app == null ? "" : Datos.s(app.equipoPorId(idEquipo), "escudo");
    }

    /**
     * Loads the image of a stored photo (by name) or a newly chosen one (data URL).
     *
     * @param valor stored name or data URL
     * @return the image, or {@code null} if there is none or it cannot be read
     */
    static Image imagen(String valor) {
        if (valor == null || valor.isEmpty()) {
            return null;
        }
        if (valor.startsWith("data:")) {
            return leer(decodificar(valor));
        }
        Image guardada = GUARDADAS.get(valor);
        if (guardada == null && app != null) {
            try {
                guardada = leer(app.api.foto(valor));
            } catch (Exception e) {
                // No session, deleted file or invalid name: «NN» is shown.
                guardada = null;
            }
            if (guardada != null) {
                // Names are never reused: a change brings a new name.
                GUARDADAS.put(valor, guardada);
            }
        }
        return guardada;
    }

    private static byte[] decodificar(String dataUrl) {
        int coma = dataUrl.indexOf(',');
        try {
            return coma < 0 ? null : Base64.getDecoder().decode(dataUrl.substring(coma + 1));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Image leer(byte[] datos) {
        if (datos == null || datos.length == 0) {
            return null;
        }
        Image img = new Image(new ByteArrayInputStream(datos));
        return img.isError() || img.getWidth() <= 0 ? null : img;
    }

    /**
     * Draws a player's ID-style photo at the given width (height = 4/3), or the «NN» person.
     *
     * @param foto  stored name or data URL, or {@code ""}
     * @param ancho width in pixels
     * @return the photo node
     */
    static StackPane cedula(String foto, double ancho) {
        double alto = Math.round(ancho * 4 / 3);
        Image img = imagen(foto);
        StackPane caja = new StackPane();
        caja.getStyleClass().add("foto-cedula");
        if (img != null) {
            ImageView vista = new ImageView(img);
            // Centered 3:4 crop, a little toward the top where the face is, in case the image is not cropped.
            double w = img.getWidth(), h = img.getHeight();
            double rw = Math.min(w, h * 3 / 4), rh = rw * 4 / 3;
            vista.setViewport(new Rectangle2D((w - rw) / 2, Math.max(0, (h - rh) * 0.3), rw, rh));
            vista.setFitWidth(ancho);
            vista.setFitHeight(alto);
            vista.setSmooth(true);
            caja.getChildren().add(vista);
        } else {
            caja.getChildren().add(nn(ancho, alto));
            caja.getStyleClass().add("nn-caja");
        }
        Rectangle recorte = new Rectangle(ancho, alto);
        recorte.setArcWidth(Math.max(6, ancho / 5));
        recorte.setArcHeight(Math.max(6, ancho / 5));
        caja.setClip(recorte);
        caja.setMinSize(ancho, alto);
        caja.setPrefSize(ancho, alto);
        caja.setMaxSize(ancho, alto);
        return caja;
    }

    /** Draws the «NN» person (no photo): background, head, shoulders and the NN text, sized like the web (30x40). */
    private static Node nn(double ancho, double alto) {
        Region fondo = new Region();
        fondo.getStyleClass().add("nn-fondo");
        fondo.setPrefSize(ancho, alto);
        javafx.scene.shape.Circle cabeza = new javafx.scene.shape.Circle(15, 13.5, 6.5);
        SVGPath hombros = new SVGPath();
        hombros.setContent("M3.5 40C3.5 32 8.5 27.5 15 27.5S26.5 32 26.5 40Z");
        cabeza.getStyleClass().add("nn-figura");
        hombros.getStyleClass().add("nn-figura");
        javafx.scene.Group figura = new javafx.scene.Group(cabeza, hombros);
        figura.getTransforms().add(new javafx.scene.transform.Scale(ancho / 30, alto / 40, 0, 0));
        // A Pane does not move its children.
        javafx.scene.layout.Pane lienzo = new javafx.scene.layout.Pane(figura);
        lienzo.setPrefSize(ancho, alto);
        Label texto = new Label("NN");
        texto.getStyleClass().add("nn-texto");
        texto.setStyle("-fx-font-size: " + Math.max(6, ancho * 0.25) + "px;");
        StackPane.setAlignment(texto, Pos.BOTTOM_CENTER);
        texto.setTranslateY(-alto * 0.01);
        StackPane s = new StackPane(fondo, lienzo, texto);
        s.setMouseTransparent(true);
        return s;
    }

    /**
     * Draws the crest image fitted into the space of the initials crest.
     *
     * @param escudo crest name or data URL
     * @param tamano size in pixels
     * @return the crest node, or {@code null} if there is none or it cannot be read
     */
    static Node escudo(String escudo, double tamano) {
        Image img = imagen(escudo);
        if (img == null) {
            return null;
        }
        ImageView vista = new ImageView(img);
        vista.setPreserveRatio(true);
        vista.setFitWidth(tamano);
        vista.setFitHeight(tamano * 1.14);
        vista.setSmooth(true);
        StackPane s = new StackPane(vista);
        s.getStyleClass().add("escudo-imagen");
        s.setMinSize(tamano, tamano * 1.14);
        s.setPrefSize(tamano, tamano * 1.14);
        s.setMaxSize(tamano, tamano * 1.14);
        return s;
    }

    /**
     * Opens the image chooser and returns the chosen photo as a data URL. Errors such as a file too large or not
     * an image are reported through {@code alError}.
     *
     * @param desde    node whose window owns the chooser
     * @param esEscudo whether a crest is being chosen
     * @param alError  receives error messages
     * @return the data URL, or {@code null} if cancelled or invalid
     */
    static String elegir(Node desde, boolean esEscudo, Consumer<String> alError) {
        FileChooser selector = new FileChooser();
        selector.setTitle(esEscudo ? "Escudo del equipo" : "Foto del jugador (tipo cédula)");
        selector.getExtensionFilters().add(new FileChooser.ExtensionFilter("Imágenes (JPG, PNG, GIF)", "*.jpg", "*.jpeg", "*.png", "*.gif"));
        File archivo;
        try {
            archivo = Dialogos.elegirArchivo(selector, (Stage) desde.getScene().getWindow());
        } catch (RuntimeException e) {
            alError.accept("No se pudo abrir el selector de archivos. Intente de nuevo.");
            return null;
        }
        return archivo == null ? null : desdeArchivo(archivo, alError);
    }

    /**
     * Reads an image file into a data URL.
     *
     * @param archivo image file
     * @param alError receives the error message when the file is not usable
     * @return the data URL, or {@code null} if the file is not usable
     */
    static String desdeArchivo(File archivo, Consumer<String> alError) {
        try {
            if (archivo.length() > MAXIMO_BYTES) {
                alError.accept("La imagen es muy pesada (máximo 5 MB).");
                return null;
            }
            byte[] bytes = java.nio.file.Files.readAllBytes(archivo.toPath());
            if (leer(bytes) == null) {
                alError.accept("No se pudo leer esa imagen. Escoja un archivo JPG, PNG o GIF.");
                return null;
            }
            String nombre = archivo.getName().toLowerCase();
            String tipo = nombre.endsWith(".png") ? "png" : nombre.endsWith(".gif") ? "gif" : "jpeg";
            return "data:image/" + tipo + ";base64," + Base64.getEncoder().encodeToString(bytes);
        } catch (java.io.IOException | RuntimeException e) {
            alError.accept("No se pudo abrir el archivo. Revise que sea una imagen JPG o PNG y que no esté abierta en otro programa.");
            return null;
        }
    }

    /**
     * Handles a click on a photo or crest: without one it opens the chooser at once; with one it shows a
     * «Cambiar foto / Eliminar foto» menu.
     *
     * @param ancla     node the menu is anchored to
     * @param tieneFoto whether there is a photo now
     * @param esEscudo  whether it is a crest
     * @param enviar    receives the new data URL, or {@code ""} to delete it
     * @param alError   receives error messages
     */
    static void tocar(Node ancla, boolean tieneFoto, boolean esEscudo, Consumer<String> enviar, Consumer<String> alError) {
        Runnable cambiar = () -> {
            String nueva = elegir(ancla, esEscudo, alError);
            if (nueva != null) {
                enviar.accept(nueva);
            }
        };
        if (!tieneFoto) {
            cambiar.run();
            return;
        }
        String cosa = esEscudo ? "escudo" : "foto";
        MenuItem cambio = new MenuItem("Cambiar " + cosa);
        cambio.setOnAction(e -> cambiar.run());
        MenuItem quitar = new MenuItem("Eliminar " + cosa);
        quitar.setOnAction(e -> enviar.accept(""));
        ContextMenu menu = new ContextMenu(cambio, quitar);
        // The menu is another window: it carries the theme classes so its colors (-texto, -vidrio-denso…) exist.
        menu.getStyleClass().addAll("raiz", "menu-foto");
        if (app != null && app.claro) {
            menu.getStyleClass().add("claro");
        }
        menu.show(ancla, Side.BOTTOM, 0, 4);
    }

    /**
     * Marks a node as clickable to change the photo: hand cursor, highlight and keyboard access.
     *
     * @param nodo   node to mark
     * @param ayuda  accessible help text
     * @param accion action to run
     */
    static void tocable(Node nodo, String ayuda, Runnable accion) {
        nodo.getStyleClass().add("foto-tocable");
        nodo.setCursor(javafx.scene.Cursor.HAND);
        nodo.setFocusTraversable(true);
        nodo.setAccessibleHelp(ayuda);
        javafx.scene.control.Tooltip.install(nodo, new javafx.scene.control.Tooltip(ayuda));
        nodo.setOnMouseClicked(e -> {
            if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                e.consume();
                accion.run();
            }
        });
        nodo.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER || e.getCode() == javafx.scene.input.KeyCode.SPACE) {
                e.consume();
                accion.run();
            }
        });
    }
}
