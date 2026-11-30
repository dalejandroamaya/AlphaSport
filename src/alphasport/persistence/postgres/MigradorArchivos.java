package alphasport.persistence.postgres;

import alphasport.model.Campeonato;
import alphasport.model.Comentario;
import alphasport.model.Noticia;
import alphasport.persistence.ArchivoRepositorioCampeonato;
import alphasport.persistence.ArchivoRepositorioHistorial;
import alphasport.persistence.ArchivoRepositorioNoticias;
import alphasport.persistence.PersistenciaException;
import java.nio.file.Path;
import java.util.List;

/**
 * Command-line tool that copies the file storage in {@code datos/} ({@code campeonato.dat},
 * {@code historial/} and {@code noticias.dat}) into PostgreSQL. It never deletes the files and skips anything
 * the database already contains.
 */
public final class MigradorArchivos {

    private MigradorArchivos() {
    }

    /**
     * Runs the migration and prints one line per item; exits with status {@code 1} on a database error.
     *
     * @param args optional data folder; {@code datos} by default
     */
    public static void main(String[] args) {
        Path carpeta = Path.of(args.length > 0 ? args[0] : "datos");
        try (ConexionDB conexion = new ConexionDB(ConexionDB.leerConfiguracion(ConexionDB.ARCHIVO))) {
            conexion.verificar();
            System.out.println("Pasando " + carpeta + " a " + conexion.getConfiguracion());
            migrar(conexion, carpeta).forEach(linea -> System.out.println("  " + linea));
        } catch (PersistenciaException e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }

    /**
     * Copies the championship, the history and the news from the folder into the database.
     *
     * @param conexion database connection
     * @param carpeta  folder with the old data files
     * @return one line per item describing what was copied or skipped
     * @throws PersistenciaException if a file cannot be read or the database rejects a write
     */
    public static List<String> migrar(ConexionDB conexion, Path carpeta) throws PersistenciaException {
        return List.of(campeonato(conexion, carpeta), historial(conexion, carpeta), noticias(conexion, carpeta));
    }

    private static String campeonato(ConexionDB conexion, Path carpeta) throws PersistenciaException {
        ArchivoRepositorioCampeonato archivo = new ArchivoRepositorioCampeonato(carpeta);
        if (!archivo.existe()) {
            return "Campeonato: no hay archivo.";
        }
        Campeonato c = archivo.cargar().orElseThrow();
        boolean yaEsta = new PostgresRepositorioCampeonatos(conexion).activos().stream().anyMatch(a -> a.codigo().equals(c.getCodigo()));
        if (yaEsta) {
            return "Campeonato: «" + c.getNombreCampeonato() + "» ya está en la base de datos; no se cambió.";
        }
        // Stored as one more active championship without an owner, so an organizer can take it.
        PostgresRepositorioCampeonato.nuevo(conexion).guardar(c);
        return "Campeonato: «" + c.getNombreCampeonato() + "» (" + c.getEquipos().size() + " equipos, " + c.getPartidos().size() + " partidos).";
    }

    private static String historial(ConexionDB conexion, Path carpeta) throws PersistenciaException {
        PostgresRepositorioHistorial base = new PostgresRepositorioHistorial(conexion);
        List<String> existentes = base.listar().stream().map(Campeonato::getCodigo).toList();
        int pasados = 0;
        for (Campeonato c : new ArchivoRepositorioHistorial(carpeta).listar()) {
            if (!existentes.contains(c.getCodigo())) {
                base.archivar(c);
                pasados++;
            }
        }
        return "Historial: " + pasados + " campeonatos.";
    }

    private static String noticias(ConexionDB conexion, Path carpeta) throws PersistenciaException {
        PostgresRepositorioNoticias base = new PostgresRepositorioNoticias(conexion);
        if (!base.publicadas().isEmpty() || !base.pendientes().isEmpty()) {
            return "Noticias: la base de datos ya tiene noticias; no se cambió.";
        }
        List<Noticia> todas = new ArchivoRepositorioNoticias(carpeta).todas();
        for (Noticia n : todas) {
            base.insertar(n);
            for (Comentario c : n.getComentarios()) {
                base.insertarComentario(n.getId(), c);
            }
        }
        return "Noticias: " + todas.size() + ".";
    }
}
