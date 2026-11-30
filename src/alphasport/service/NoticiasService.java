package alphasport.service;

import alphasport.model.Comentario;
import alphasport.model.Noticia;
import alphasport.model.Rol;
import alphasport.persistence.PersistenciaException;
import alphasport.persistence.RepositorioImagenes;
import alphasport.persistence.RepositorioNoticias;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;

/**
 * News use cases: the organizer creates, edits, approves and deletes news and comments; the fan proposes news,
 * which stay pending, and comments on published ones. Every query and change goes to the
 * {@link RepositorioNoticias} and photos to the {@link RepositorioImagenes}; no list is kept here. Who may call
 * each method is enforced by {@code ApiControlador}.
 */
public class NoticiasService {

    /** Maximum title length. */
    public static final int MAXIMO_TITULO = 120;
    /** Maximum body length. */
    public static final int MAXIMO_CUERPO = 4000;
    /** Maximum comment length. */
    public static final int MAXIMO_COMENTARIO = 500;
    /** Maximum author-name length; longer names are cut. */
    public static final int MAXIMO_NOMBRE = 40;
    /** Maximum photo size in bytes; the screens shrink photos before sending them. */
    public static final int MAXIMO_IMAGEN = 5 * 1024 * 1024;

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /**
     * Photo sent by a screen, already validated.
     *
     * @param datos     image bytes
     * @param extension real image type: {@code jpg}, {@code png}, {@code gif} or {@code webp}
     */
    public record Imagen(byte[] datos, String extension) {
    }

    private final RepositorioNoticias repositorio;
    private final RepositorioImagenes imagenes;
    // Championship code of this feed; null shows every news item without separating by championship.
    private final String campeonato;

    /**
     * Creates the service for all news, without separating by championship.
     *
     * @param repositorio news storage
     * @param imagenes    photo storage
     */
    public NoticiasService(RepositorioNoticias repositorio, RepositorioImagenes imagenes) {
        this(repositorio, imagenes, null);
    }

    private NoticiasService(RepositorioNoticias repositorio, RepositorioImagenes imagenes, String campeonato) {
        this.repositorio = repositorio;
        this.imagenes = imagenes;
        this.campeonato = campeonato;
    }

    /**
     * Returns the feed of one championship: it shows its own news plus the general ones, new news belong to it
     * and only its own news can be moderated.
     *
     * @param codigoCampeonato championship code
     * @return the service bound to that championship
     */
    public NoticiasService de(String codigoCampeonato) {
        return new NoticiasService(repositorio, imagenes, codigoCampeonato);
    }

    /**
     * Returns the championship this feed is bound to.
     *
     * @return the championship code, or {@code null} for all news
     */
    public String getCampeonato() {
        return campeonato;
    }

    /**
     * Creates the service with photos kept in memory, for the tests.
     *
     * @param repositorio news storage
     */
    public NoticiasService(RepositorioNoticias repositorio) {
        this(repositorio, new alphasport.persistence.RepositorioImagenesEnMemoria());
    }

    /**
     * Returns the public feed: approved news only, newest first.
     *
     * @return the published news
     * @throws ReglaNegocioException with code {@code CONEXION} if the storage cannot be read
     */
    public List<Noticia> publicadas() {
        return leer(() -> repositorio.publicadas(campeonato));
    }

    /**
     * Returns the fans' proposals waiting for moderation, which only the organizer sees.
     *
     * @return the pending news
     * @throws ReglaNegocioException with code {@code CONEXION} if the storage cannot be read
     */
    public List<Noticia> pendientes() {
        return leer(() -> repositorio.pendientes(campeonato));
    }

    /**
     * Finds a news item visible in this feed (its own or a general one); one from another championship is
     * treated as missing.
     *
     * @param id news identifier
     * @return the news item
     * @throws ReglaNegocioException if it does not exist or belongs to another championship, or with code
     *                               {@code CONEXION} if the storage cannot be read
     */
    public Noticia buscar(int id) {
        return leer(() -> repositorio.buscar(id)).filter(n -> RepositorioNoticias.delCampeonato(n, campeonato))
                .orElseThrow(() -> new ReglaNegocioException("La noticia no existe (quizá ya fue eliminada)."));
    }

    /** Finds a news item to moderate; general news cannot be moderated from a championship feed. */
    private Noticia buscarParaModerar(int id) {
        Noticia n = buscar(id);
        if (campeonato != null && !campeonato.equals(n.getCampeonato())) {
            throw new ReglaNegocioException("PERMISO", "Esa noticia no es de este campeonato: solo se moderan las del campeonato que gestiona.");
        }
        return n;
    }

    private Noticia enEsteCampeonato(Noticia n) {
        n.setCampeonato(campeonato);
        return n;
    }

    private interface Lectura<T> {
        T leer() throws PersistenciaException;
    }

    private static <T> T leer(Lectura<T> lectura) {
        try {
            return lectura.leer();
        } catch (PersistenciaException e) {
            throw new ReglaNegocioException("CONEXION", e.getMessage());
        }
    }

    /**
     * Returns the bytes of a news photo. Only photos of published news are served, or of any news when
     * {@code incluirPendientes} is set for the organizer, so nobody can fetch arbitrary files.
     *
     * @param nombre            stored photo name
     * @param incluirPendientes whether photos of pending news may be returned
     * @return the photo bytes, or {@code null} if it is not visible or does not exist
     * @throws PersistenciaException if the storage cannot be read
     */
    public byte[] imagen(String nombre, boolean incluirPendientes) throws PersistenciaException {
        return repositorio.imagenVisible(nombre, incluirPendientes) ? imagenes.leer(nombre) : null;
    }

    /**
     * Stores a news item proposed by a fan; it stays pending until the organizer approves it.
     *
     * @param titulo title, 3 to {@link #MAXIMO_TITULO} characters
     * @param cuerpo body, 10 to {@link #MAXIMO_CUERPO} characters
     * @param autor  author name; {@code Visitante} if blank
     * @param imagen optional photo
     * @return the stored proposal
     * @throws ReglaNegocioException if the title or body is invalid
     * @throws PersistenciaException if the storage rejects the news or its photo
     */
    public Noticia proponer(String titulo, String cuerpo, String autor, Imagen imagen) throws PersistenciaException {
        String nombre = limpiarNombre(autor, "Visitante");
        Noticia n = enEsteCampeonato(new Noticia(0, validarTitulo(titulo), validarCuerpo(cuerpo), nombre, Rol.AFICIONADO, ahora()));
        if (imagen != null) {
            n.setImagenRuta(imagenes.guardar(imagen.datos(), imagen.extension()));
        }
        repositorio.insertar(n);
        return n;
    }

    /**
     * Adds a comment to a published news item; text and name go through {@link FiltroPalabras}.
     *
     * @param idNoticia news identifier
     * @param autor     author name; {@code Anónimo} if blank
     * @param texto     comment text, up to {@link #MAXIMO_COMENTARIO} characters
     * @return the stored comment
     * @throws ReglaNegocioException if the news does not exist or is not published, or the text is empty or too long
     * @throws PersistenciaException if the storage rejects the comment
     */
    public Comentario comentar(int idNoticia, String autor, String texto) throws PersistenciaException {
        Noticia n = buscar(idNoticia);
        if (!n.isAprobado()) {
            throw new ReglaNegocioException("Solo se puede comentar una noticia publicada.");
        }
        String limpio = texto == null ? "" : texto.trim();
        if (limpio.isEmpty()) {
            throw new ReglaNegocioException("Escriba el comentario.");
        }
        if (limpio.length() > MAXIMO_COMENTARIO) {
            throw new ReglaNegocioException("El comentario puede tener hasta " + MAXIMO_COMENTARIO + " caracteres.");
        }
        Comentario c = new Comentario(0, FiltroPalabras.sanear(limpiarNombre(autor, "Anónimo")),
                FiltroPalabras.sanear(limpio), ahora());
        repositorio.insertarComentario(idNoticia, c);
        return c;
    }

    /**
     * Creates or edits an official news item, which is left published; editing a pending proposal also
     * publishes it.
     *
     * @param id           news identifier, or {@code null} to create one
     * @param titulo       title
     * @param cuerpo       body
     * @param imagen       new photo, or {@code null} to keep the current one
     * @param quitarImagen whether to remove the current photo when no new one is given
     * @return the stored news item
     * @throws ReglaNegocioException if the title or body is invalid, or the news does not belong to this championship
     * @throws PersistenciaException if the storage rejects the news or its photo
     */
    public Noticia publicar(Integer id, String titulo, String cuerpo, Imagen imagen, boolean quitarImagen) throws PersistenciaException {
        String t = validarTitulo(titulo), c = validarCuerpo(cuerpo);
        Noticia n;
        if (id == null) {
            n = enEsteCampeonato(new Noticia(0, t, c, "Administración", Rol.ORGANIZADOR, ahora()));
        } else {
            n = buscarParaModerar(id);
            n.setTitulo(t);
            n.setCuerpo(c);
            n.setAprobado(true);
        }
        if (imagen != null || quitarImagen) {
            if (n.tieneImagen()) {
                imagenes.eliminar(n.getImagenRuta());
            }
            n.setImagenRuta(imagen == null ? "" : imagenes.guardar(imagen.datos(), imagen.extension()));
        }
        if (id == null) {
            repositorio.insertar(n);
        } else {
            repositorio.actualizar(n);
        }
        return n;
    }

    /**
     * Approves a proposal, which moves it to the public feed.
     *
     * @param id news identifier
     * @return the approved news item
     * @throws ReglaNegocioException if it does not exist or does not belong to this championship
     * @throws PersistenciaException if the storage rejects the change
     */
    public Noticia aprobar(int id) throws PersistenciaException {
        Noticia n = buscarParaModerar(id);
        n.setAprobado(true);
        repositorio.actualizar(n);
        return n;
    }

    /**
     * Rejects a proposal or deletes a published news item, with its photo and comments.
     *
     * @param id news identifier
     * @throws ReglaNegocioException if it does not exist or does not belong to this championship
     * @throws PersistenciaException if the storage rejects the deletion
     */
    public void eliminar(int id) throws PersistenciaException {
        Noticia n = buscarParaModerar(id);
        repositorio.eliminar(id);
        if (n.tieneImagen()) {
            imagenes.eliminar(n.getImagenRuta());
        }
    }

    /**
     * Deletes a comment of a news item of this championship.
     *
     * @param idNoticia    news identifier
     * @param idComentario comment identifier
     * @throws ReglaNegocioException if the news or the comment does not exist, or the news belongs to another championship
     * @throws PersistenciaException if the storage rejects the deletion
     */
    public void eliminarComentario(int idNoticia, int idComentario) throws PersistenciaException {
        buscarParaModerar(idNoticia);
        if (!repositorio.eliminarComentario(idNoticia, idComentario)) {
            throw new ReglaNegocioException("El comentario no existe.");
        }
    }

    /**
     * Reads a photo sent as a data URL ({@code data:image/png;base64,...}), as the web and the desktop send it.
     * Only real JPG, PNG, GIF and WEBP files are accepted; the type is checked from the bytes.
     *
     * @param dataUrl photo as a data URL
     * @return the photo, or {@code null} if the text is empty
     * @throws ReglaNegocioException if the format is invalid, the data is damaged, it exceeds
     *                               {@link #MAXIMO_IMAGEN} or it is not a supported image
     */
    public static Imagen imagenDesdeDataUrl(String dataUrl) {
        if (dataUrl == null || dataUrl.isBlank()) {
            return null;
        }
        int coma = dataUrl.indexOf(',');
        if (!dataUrl.startsWith("data:image/") || coma < 0 || !dataUrl.substring(0, coma).endsWith(";base64")) {
            throw new ReglaNegocioException("La foto no tiene un formato válido.");
        }
        byte[] datos;
        try {
            datos = Base64.getDecoder().decode(dataUrl.substring(coma + 1));
        } catch (IllegalArgumentException e) {
            throw new ReglaNegocioException("La foto está dañada.");
        }
        if (datos.length > MAXIMO_IMAGEN) {
            throw new ReglaNegocioException("La foto es muy pesada (máximo 5 MB).");
        }
        String extension = extensionReal(datos);
        if (extension == null) {
            throw new ReglaNegocioException("El archivo no es una imagen JPG, PNG, GIF o WEBP.");
        }
        return new Imagen(datos, extension);
    }

    /**
     * Detects the image type from its first bytes instead of trusting the file name.
     *
     * @param d image bytes
     * @return {@code jpg}, {@code png}, {@code gif} or {@code webp}, or {@code null} for any other content
     */
    static String extensionReal(byte[] d) {
        if (d.length > 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8) {
            return "jpg";
        }
        if (d.length > 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') {
            return "png";
        }
        if (d.length > 6 && d[0] == 'G' && d[1] == 'I' && d[2] == 'F') {
            return "gif";
        }
        if (d.length > 12 && d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F' && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') {
            return "webp";
        }
        return null;
    }

    private static String validarTitulo(String titulo) {
        String t = titulo == null ? "" : titulo.trim();
        if (t.length() < 3) {
            throw new ReglaNegocioException("Escriba un título (al menos 3 caracteres).");
        }
        if (t.length() > MAXIMO_TITULO) {
            throw new ReglaNegocioException("El título puede tener hasta " + MAXIMO_TITULO + " caracteres.");
        }
        return t;
    }

    private static String validarCuerpo(String cuerpo) {
        String c = cuerpo == null ? "" : cuerpo.trim();
        if (c.length() < 10) {
            throw new ReglaNegocioException("Escriba el texto de la noticia (al menos 10 caracteres).");
        }
        if (c.length() > MAXIMO_CUERPO) {
            throw new ReglaNegocioException("La noticia puede tener hasta " + MAXIMO_CUERPO + " caracteres.");
        }
        return c;
    }

    private static String limpiarNombre(String nombre, String porDefecto) {
        String n = nombre == null ? "" : nombre.trim();
        if (n.isEmpty()) {
            return porDefecto;
        }
        return n.length() > MAXIMO_NOMBRE ? n.substring(0, MAXIMO_NOMBRE) : n;
    }

    private static String ahora() {
        return LocalDateTime.now().format(FORMATO_FECHA);
    }
}
