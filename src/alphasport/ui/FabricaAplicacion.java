package alphasport.ui;

import alphasport.persistence.PersistenciaException;
import alphasport.persistence.postgres.ConexionDB;
import alphasport.persistence.postgres.PostgresImagenes;
import alphasport.persistence.postgres.PostgresRepositorioCampeonatos;
import alphasport.persistence.postgres.PostgresRepositorioHistorial;
import alphasport.persistence.postgres.PostgresRepositorioNoticias;
import alphasport.persistence.postgres.PostgresRepositorioUsuarios;
import alphasport.service.AutenticacionService;
import alphasport.service.CampeonatoService;
import alphasport.service.ClavesPbkdf2;
import alphasport.service.FotosService;
import alphasport.service.GestorCampeonatos;
import alphasport.service.NoticiasService;
import alphasport.service.SesionService;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Composition root: the only place that wires the application (connection, repositories, services and
 * controller) for both the desktop and the web. Each factory owns its {@link ConexionDB} and closes it with
 * {@link #close()}. It never ends the program: failures are thrown and the caller decides.
 */
public final class FabricaAplicacion implements AutoCloseable {

    /** Folder of the web interface, which also holds the desktop images and fonts. */
    public static final Path CARPETA_WEB = Path.of("web");
    /** Folder of older image files; the data itself lives in PostgreSQL. */
    public static final Path CARPETA_DATOS = Path.of("datos");

    private final Path archivoConexion;
    private ConexionDB conexion;
    private GestorCampeonatos gestor;
    private FotosService fotos;
    private PostgresImagenes imagenes;
    private NoticiasService noticias;

    /** Creates a factory that uses the settings in {@code db.properties}. */
    public FabricaAplicacion() {
        this(ConexionDB.ARCHIVO);
    }

    /**
     * Creates a factory that uses another settings file.
     *
     * @param archivoConexion connection settings file
     */
    public FabricaAplicacion(Path archivoConexion) {
        this.archivoConexion = archivoConexion;
    }

    /**
     * Returns the connection shared by every repository, opening and checking it the first time.
     *
     * @return the connection
     * @throws PersistenciaException with a clear message if the settings are invalid or the database is not ready
     */
    public ConexionDB conexion() throws PersistenciaException {
        if (conexion == null) {
            ConexionDB nueva = new ConexionDB(ConexionDB.leerConfiguracion(archivoConexion));
            nueva.verificar();
            conexion = nueva;
        }
        return conexion;
    }

    /**
     * Creates the sign-up and sign-in service over the PostgreSQL {@code usuarios} table with PBKDF2 hashes.
     *
     * @return the authentication service
     * @throws PersistenciaException if the database is not ready
     */
    public AutenticacionService autenticacion() throws PersistenciaException {
        return new AutenticacionService(new PostgresRepositorioUsuarios(conexion()), new ClavesPbkdf2());
    }

    /**
     * Returns the news service, creating it the first time.
     *
     * @return the news service
     * @throws PersistenciaException if the database is not ready
     */
    public NoticiasService noticias() throws PersistenciaException {
        if (noticias == null) {
            noticias = new NoticiasService(new PostgresRepositorioNoticias(conexion()), imagenes());
        }
        return noticias;
    }

    /**
     * Returns the manager of the active championships. Each championship gets its own service sharing the
     * connection, the history and the photo store.
     *
     * @return the championship manager
     * @throws PersistenciaException if the {@code web/} folder is missing or the database is not ready
     */
    public GestorCampeonatos gestor() throws PersistenciaException {
        if (gestor == null) {
            if (!Files.isRegularFile(CARPETA_WEB.resolve("index.html"))) {
                throw new PersistenciaException("No se encontró la carpeta web/. Ejecute el programa desde la carpeta del proyecto.", null);
            }
            ConexionDB db = conexion();
            PostgresRepositorioHistorial historial = new PostgresRepositorioHistorial(db);
            FotosService fotos = fotos();
            gestor = new GestorCampeonatos(new PostgresRepositorioCampeonatos(db), historial, repositorio -> {
                CampeonatoService s = new CampeonatoService(repositorio, historial, db);
                s.usarFotos(fotos);
                return s;
            });
        }
        return gestor;
    }

    private FotosService fotos() throws PersistenciaException {
        if (fotos == null) {
            fotos = new FotosService(imagenes());
        }
        return fotos;
    }

    /** Creates the image store and, the first time, uploads the older local images so other computers see them. */
    private PostgresImagenes imagenes() throws PersistenciaException {
        if (imagenes == null) {
            imagenes = new PostgresImagenes(conexion(), CARPETA_DATOS.resolve("imagenes"));
            imagenes.subirArchivosAnteriores();
        }
        return imagenes;
    }

    /**
     * Creates the controller used by both interfaces: the desktop calls it directly and the web through
     * {@link ServidorWeb}.
     *
     * @return the controller
     * @throws PersistenciaException if the database or the web folder is not ready
     */
    public ApiControlador controlador() throws PersistenciaException {
        return new ApiControlador(gestor(), new SesionService(autenticacion()), noticias(), fotos());
    }

    /**
     * Creates the local server of the web version.
     *
     * @return the web server
     * @throws PersistenciaException if the database or the web folder is not ready
     */
    public ServidorWeb servidorWeb() throws PersistenciaException {
        return new ServidorWeb(CARPETA_WEB, controlador());
    }

    @Override
    public void close() {
        if (conexion != null) {
            conexion.close();
            conexion = null;
        }
    }
}
