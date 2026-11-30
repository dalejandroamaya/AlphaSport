package alphasport.ui.escritorio;

import static alphasport.ui.escritorio.Aplicacion.etiqueta;
import static alphasport.ui.escritorio.Datos.b;
import static alphasport.ui.escritorio.Datos.l;
import static alphasport.ui.escritorio.Datos.m;
import static alphasport.ui.escritorio.Datos.n;
import static alphasport.ui.escritorio.Datos.s;

import java.util.List;
import java.util.Map;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Match detail: a header with the score and the tabs «Resumen», «Calificaciones» [REQ-07]
 * ({@link VistaCalificaciones}), «Cara a cara», «Racha» and «Alineaciones» ({@link VistaAlineaciones}). It draws
 * the JSON of {@code ApiControlador.consultar("partido/{id}")} and computes nothing.
 */
final class VistaDetallePartido {

    private VistaDetallePartido() {
    }

    /**
     * What the organizer can click in the match to change or delete photos, without extra buttons: a player's
     * photo in the line-up and each team's crest in the header.
     */
    interface Edicion {
        /**
         * Edits a player's photo.
         *
         * @param ancla    clicked node
         * @param idEquipo team id
         * @param jugador  player as JSON
         */
        void foto(Node ancla, int idEquipo, Map<String, Object> jugador);

        /**
         * Edits a team's crest.
         *
         * @param ancla    clicked node
         * @param idEquipo team id
         */
        void escudo(Node ancla, int idEquipo);
    }

    /**
     * Builds the match detail.
     *
     * @param detalle       match detail as JSON
     * @param edicion       photo editing, or {@code null} when photos and crests are view-only (fan)
     * @param irAVotaciones takes the fan to «Votaciones», or {@code null} to not offer it (organizer)
     * @return the detail node
     */
    static Node construir(Map<String, Object> detalle, Edicion edicion, Runnable irAVotaciones) {
        Map<String, Object> p = m(detalle, "partido");
        TabPane pestanas = new TabPane(
                new Tab("Resumen", resumen(p)),
                new Tab("Calificaciones", VistaCalificaciones.construir(m(detalle, "calificaciones"), p, irAVotaciones)),
                new Tab("Cara a cara", caraACara(m(detalle, "caraACara"), p)),
                new Tab("Racha", racha(m(detalle, "racha"), p)),
                new Tab("Alineaciones", VistaAlineaciones.construir(m(detalle, "alineaciones"), p, edicion)));
        pestanas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        pestanas.getStyleClass().add("detalle-pestanas");
        return new VBox(18, cabecera(p, edicion), pestanas);
    }

    private static Node cabecera(Map<String, Object> p, Edicion edicion) {
        Label local = etiqueta(s(p, "localNombre"), "detalle-equipo");
        Label visitante = etiqueta(s(p, "visitanteNombre"), "detalle-equipo");
        if (n(p, "ganador") == n(p, "local")) {
            local.getStyleClass().add("ganador");
        }
        if (n(p, "ganador") == n(p, "visitante")) {
            visitante.getStyleClass().add("ganador");
        }
        boolean conMarcador = Aplicacion.conMarcador(p);
        VBox centro = new VBox(4, etiqueta(conMarcador ? n(p, "gl") + " - " + n(p, "gv") : "VS", conMarcador ? "cifras" : "vs"));
        if (b(p, "penales")) {
            centro.getChildren().add(etiqueta(n(p, "pl") + "-" + n(p, "pv") + " pen", "penales-texto"));
        }
        centro.getChildren().add(Aplicacion.etiquetaEstado(s(p, "estado")));
        centro.setAlignment(Pos.CENTER);
        centro.setMinWidth(130);
        VBox izq = new VBox(8, escudoCabecera(p, "local", "localNombre", edicion), local);
        VBox der = new VBox(8, escudoCabecera(p, "visitante", "visitanteNombre", edicion), visitante);
        izq.setAlignment(Pos.CENTER);
        der.setAlignment(Pos.CENTER);
        HBox.setHgrow(izq, Priority.ALWAYS);
        HBox.setHgrow(der, Priority.ALWAYS);
        izq.setMaxWidth(Double.MAX_VALUE);
        der.setMaxWidth(Double.MAX_VALUE);
        HBox marcador = new HBox(10, izq, centro, der);
        marcador.setAlignment(Pos.CENTER);
        String fecha = s(p, "fecha").matches("\\d{4}-\\d{2}-\\d{2}") ? Datos.fecha(p) : "Fecha por definir";
        String sede = s(p, "sede").isEmpty() ? "" : " · " + s(p, "sede");
        Label meta = etiqueta(fecha + sede, "sutil", "centro");
        meta.setMaxWidth(Double.MAX_VALUE);
        VBox caja = new VBox(6, marcador, meta);
        caja.getStyleClass().addAll("vidrio", "detalle-cabecera");
        return caja;
    }

    /** Builds the {@code {id, nombre, escudo}} map used to draw a team's crest. */
    private static Map<String, Object> mapa(Map<String, Object> p, String id, String nombre) {
        return Datos.mapa("id", n(p, id), "nombre", s(p, nombre), "escudo", Fotos.escudoDe(n(p, id)));
    }

    /** Builds the header crest; the organizer clicks it to change or delete it. */
    private static Node escudoCabecera(Map<String, Object> p, String id, String nombre, Edicion edicion) {
        javafx.scene.layout.StackPane escudo = Aplicacion.escudo(mapa(p, id, nombre), 46);
        if (edicion != null && n(p, id) > 0) {
            Fotos.tocable(escudo, "Escudo de " + s(p, nombre) + ": cambiar o eliminar", () -> edicion.escudo(escudo, n(p, id)));
        }
        return escudo;
    }

    /**
     * Builds the statistics of this match: per-team figures and the goals, substitutions and cards minute by
     * minute.
     */
    private static Node resumen(Map<String, Object> p) {
        VBox caja = new VBox(16);
        caja.getStyleClass().add("detalle-panel");
        if (!Aplicacion.conMarcador(p)) {
            caja.getChildren().add(etiqueta("El partido todavía no se juega. Aquí aparecerán los goles, los cambios y las tarjetas.", "vacio"));
            return caja;
        }
        int local = n(p, "local"), visitante = n(p, "visitante");
        List<Map<String, Object>> tarjetas = l(p, "tarjetas"), cambios = l(p, "cambios"), goles = l(p, "goles");
        java.util.function.BiFunction<Integer, String, Long> contar = (equipo, tipo) -> switch (tipo) {
            case "GOL" -> goles.stream().filter(g -> n(g, "equipo") == equipo).count();
            case "CAMBIO" -> cambios.stream().filter(x -> n(x, "equipo") == equipo).count();
            default -> tarjetas.stream().filter(t -> n(t, "equipo") == equipo && (tipo.equals("ROJA") == s(t, "tipo").equals("ROJA"))).count();
        };
        VBox cifras = new VBox(12);
        cifras.setMaxWidth(620);
        cifras.getChildren().add(cifraDuelo("Goles", n(p, "gl"), n(p, "gv")));
        for (String[] c : new String[][]{{"Cambios", "CAMBIO"}, {"Amarillas", "AMARILLA"}, {"Rojas", "ROJA"}}) {
            cifras.getChildren().add(cifraDuelo(c[0], contar.apply(local, c[1]), contar.apply(visitante, c[1])));
        }
        HBox centroCifras = new HBox(cifras);
        centroCifras.setAlignment(Pos.CENTER);
        HBox.setHgrow(cifras, Priority.ALWAYS);
        caja.getChildren().addAll(centroCifras, etiqueta("Minuto a minuto", "h3"));

        // Events by minute; those without a minute go last.
        List<Object[]> eventos = new java.util.ArrayList<>();
        for (Map<String, Object> g : goles) {
            Label autor = etiqueta("#" + n(g, "autorDorsal") + " " + s(g, "autorNombre") + (b(g, "enContra") ? " (en contra)" : ""), "jugador-texto");
            VBox textos = new VBox(1, autor);
            if (n(g, "asistente") != 0) {
                textos.getChildren().add(etiqueta("Asistencia: #" + n(g, "asistenteDorsal") + " " + s(g, "asistenteNombre"), "sutil", "pequeno"));
            }
            eventos.add(new Object[]{n(g, "minuto"), n(g, "equipo"), Aplicacion.icono(Aplicacion.ICONO_DADO, "icono-mini", "icono-gol"), textos});
        }
        for (Map<String, Object> x : cambios) {
            Label entra = etiqueta("Entra #" + n(x, "entraDorsal") + " " + s(x, "entraNombre"), "entra-texto");
            Label sale = etiqueta("Sale #" + n(x, "saleDorsal") + " " + s(x, "saleNombre"), "sale-texto");
            eventos.add(new Object[]{n(x, "minuto"), n(x, "equipo"), Aplicacion.iconoCambio(), new VBox(1, entra, sale)});
        }
        for (Map<String, Object> t : tarjetas) {
            boolean roja = s(t, "tipo").equals("ROJA");
            javafx.scene.layout.Region carton = new javafx.scene.layout.Region();
            carton.getStyleClass().addAll("carton", roja ? "carton-roja" : "carton-amarilla");
            carton.setMinSize(12, 17);
            carton.setMaxSize(12, 17);
            carton.setRotate(-6);
            int fechas = n(t, "fechas");
            eventos.add(new Object[]{n(t, "minuto"), n(t, "equipo"), carton, new VBox(1, etiqueta("#" + n(t, "dorsal") + " " + s(t, "nombre"), "jugador-texto"),
                    etiqueta(roja ? "Roja · " + fechas + (fechas == 1 ? " fecha" : " fechas") + " fuera" : "Amarilla", "sutil", "pequeno"))});
        }
        if (eventos.isEmpty()) {
            caja.getChildren().add(etiqueta("No se registraron goles, cambios ni tarjetas en este partido.", "sutil"));
            return caja;
        }
        eventos.sort(java.util.Comparator.comparingInt(e -> (int) e[0] > 0 ? (int) e[0] : 999));
        // Timeline: home on the left, away on the right and the minute on the central axis.
        javafx.scene.layout.GridPane linea = new javafx.scene.layout.GridPane();
        linea.setHgap(10);
        linea.setVgap(8);
        linea.getStyleClass().add("linea-tiempo");
        javafx.scene.layout.ColumnConstraints lado = new javafx.scene.layout.ColumnConstraints();
        lado.setPercentWidth(44);
        javafx.scene.layout.ColumnConstraints eje = new javafx.scene.layout.ColumnConstraints();
        eje.setPercentWidth(12);
        eje.setHalignment(javafx.geometry.HPos.CENTER);
        linea.getColumnConstraints().addAll(lado, eje, lado);
        int fila = 0;
        for (Object[] e : eventos) {
            boolean deLocal = (int) e[1] == local;
            VBox textos = (VBox) e[3];
            HBox evento = deLocal ? new HBox(8, textos, (Node) e[2]) : new HBox(8, (Node) e[2], textos);
            evento.setAlignment(deLocal ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
            textos.setAlignment(deLocal ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
            evento.getStyleClass().add("evento");
            evento.setMaxWidth(Double.MAX_VALUE);
            Label minuto = etiqueta((int) e[0] > 0 ? e[0] + "′" : "–", "minuto-eje");
            minuto.setMinWidth(54);
            minuto.setAlignment(Pos.CENTER);
            linea.add(evento, deLocal ? 0 : 2, fila);
            linea.add(minuto, 1, fila);
            fila++;
        }
        caja.getChildren().add(linea);
        return caja;
    }

    /**
     * Builds a «2  Cambios  0» row with a bar on each side, as in TV broadcasts.
     *
     * @param titulo    figure name
     * @param izquierda home value
     * @param derecha   away value
     * @return the row
     */
    static Node cifraDuelo(String titulo, long izquierda, long derecha) {
        long total = izquierda + derecha;
        Label l = etiqueta(String.valueOf(izquierda), "cifra-duelo");
        Label r = etiqueta(String.valueOf(derecha), "cifra-duelo");
        Label t = etiqueta(titulo, "sutil");
        HBox textos = new HBox(l, Aplicacion.espacio(), t, Aplicacion.espacio(), r);
        textos.setAlignment(Pos.CENTER);
        StackPane barraIzq = barra(total == 0 ? 0 : (double) izquierda / total, true);
        StackPane barraDer = barra(total == 0 ? 0 : (double) derecha / total, false);
        HBox.setHgrow(barraIzq, Priority.ALWAYS);
        HBox.setHgrow(barraDer, Priority.ALWAYS);
        HBox barras = new HBox(4, barraIzq, barraDer);
        return new VBox(4, textos, barras);
    }

    private static StackPane barra(double fraccion, boolean izquierda) {
        javafx.scene.layout.Region fondo = new javafx.scene.layout.Region();
        fondo.getStyleClass().add("barra-fondo");
        fondo.setMaxWidth(Double.MAX_VALUE);
        javafx.scene.layout.Region lleno = new javafx.scene.layout.Region();
        lleno.getStyleClass().add(izquierda ? "barra-local" : "barra-visitante");
        StackPane sp = new StackPane(fondo, lleno);
        sp.setAlignment(izquierda ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
        sp.setPrefWidth(10);
        sp.setMinHeight(6);
        sp.setMaxHeight(6);
        lleno.maxWidthProperty().bind(sp.widthProperty().multiply(fraccion));
        lleno.setMinWidth(0);
        return sp;
    }

    private static Node caraACara(Map<String, Object> h, Map<String, Object> p) {
        List<Map<String, Object>> partidos = l(h, "partidos");
        VBox caja = new VBox(14);
        caja.getStyleClass().add("detalle-panel");
        if (partidos.isEmpty()) {
            caja.getChildren().add(etiqueta("Estos equipos no se han enfrentado antes.", "vacio"));
            return caja;
        }
        HBox resumen = new HBox(12,
                cifra(n(h, "victoriasLocal"), "Victorias " + s(p, "localNombre"), "cifra-victoria"),
                cifra(n(h, "empates"), "Empates", "cifra-empate"),
                cifra(n(h, "victoriasVisitante"), "Victorias " + s(p, "visitanteNombre"), "cifra-victoria"));
        resumen.setAlignment(Pos.CENTER);
        caja.getChildren().addAll(resumen, etiqueta("Últimos enfrentamientos", "h3"));
        for (Map<String, Object> r : partidos) {
            caja.getChildren().add(filaPartido(r, null));
        }
        return caja;
    }

    private static Node cifra(int valor, String texto, String clase) {
        Label numero = etiqueta(String.valueOf(valor), "cifras");
        Label rotulo = etiqueta(texto, "sutil", "pequeno");
        rotulo.setWrapText(true);
        VBox v = new VBox(2, numero, rotulo);
        v.setAlignment(Pos.CENTER);
        v.getStyleClass().addAll("vidrio", "detalle-cifra", clase);
        v.setPrefWidth(170);
        return v;
    }

    /** Builds a previous-match row, preceded by the V/E/D box when there is a result (form). */
    private static Node filaPartido(Map<String, Object> r, String resultado) {
        Label contexto = etiqueta(fechaCorta(s(r, "fecha")) + s(r, "competicion")
                + (s(r, "ronda").isEmpty() ? "" : " · " + s(r, "ronda")), "sutil", "pequeno");
        Label local = etiqueta(s(r, "local"), "detalle-fila-equipo");
        Label visitante = etiqueta(s(r, "visitante"), "detalle-fila-equipo");
        if (s(r, "ganador").equalsIgnoreCase(s(r, "local"))) {
            local.getStyleClass().add("ganador");
        }
        if (s(r, "ganador").equalsIgnoreCase(s(r, "visitante"))) {
            visitante.getStyleClass().add("ganador");
        }
        local.setAlignment(Pos.CENTER_RIGHT);
        local.setPrefWidth(190);
        visitante.setPrefWidth(190);
        HBox marcador = new HBox(12, local, etiqueta(n(r, "gl") + " - " + n(r, "gv"), "detalle-fila-marcador"), visitante);
        marcador.setAlignment(Pos.CENTER_LEFT);
        HBox fila = new HBox(12);
        fila.setAlignment(Pos.CENTER_LEFT);
        if (resultado != null) {
            fila.getChildren().add(cuadroForma(resultado));
        }
        fila.getChildren().add(new VBox(2, contexto, marcador));
        fila.getStyleClass().addAll("vidrio", "detalle-fila");
        return fila;
    }

    private static String fechaCorta(String fecha) {
        return fecha.matches("\\d{4}-\\d{2}-\\d{2}")
                ? fecha.substring(8, 10) + "/" + fecha.substring(5, 7) + "/" + fecha.substring(0, 4) + " · " : "";
    }

    private static Node racha(Map<String, Object> r, Map<String, Object> p) {
        HBox columnas = new HBox(18, columnaRacha(s(p, "localNombre"), l(r, "local")),
                columnaRacha(s(p, "visitanteNombre"), l(r, "visitante")));
        columnas.getStyleClass().add("detalle-panel");
        return columnas;
    }

    private static Node columnaRacha(String equipo, List<Map<String, Object>> partidos) {
        HBox cuadros = new HBox(6);
        for (Map<String, Object> x : partidos) {
            cuadros.getChildren().add(cuadroForma(s(x, "resultado")));
        }
        VBox col = new VBox(12, etiqueta(equipo, "h3"));
        if (partidos.isEmpty()) {
            col.getChildren().add(etiqueta("Sin partidos jugados todavía.", "sutil"));
        } else {
            col.getChildren().add(cuadros);
            for (Map<String, Object> x : partidos) {
                col.getChildren().add(filaPartido(x, s(x, "resultado")));
            }
        }
        HBox.setHgrow(col, Priority.ALWAYS);
        col.setPrefWidth(420);
        return col;
    }

    /**
     * Builds a colored box: green win, yellow draw, red loss, with the letter so it does not rely on color.
     *
     * @param resultado {@code V}, {@code E} or {@code D}
     * @return the box
     */
    static Label cuadroForma(String resultado) {
        String letra = resultado.isEmpty() ? "?" : resultado.substring(0, 1);
        Label l = etiqueta(letra, "forma", "forma-" + letra);
        l.setMinSize(28, 28);
        l.setAlignment(Pos.CENTER);
        String nombre = switch (letra) {
            case "V" -> "Victoria";
            case "E" -> "Empate";
            case "D" -> "Derrota";
            default -> "";
        };
        l.setAccessibleText(nombre);
        return l;
    }
}
