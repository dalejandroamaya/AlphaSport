package alphasport.persistence;

/**
 * Storage of player ID-style photos and team crests. The championship only records each file name; the bytes live
 * here. Implementations: {@link alphasport.persistence.postgres.PostgresImagenes} (the {@code imagenes} table, used
 * by the program), {@link ArchivoRepositorioFotos} (the {@code datos/imagenes} folder) and
 * {@link RepositorioFotosEnMemoria} (tests).
 */
public interface RepositorioFotos {

    /**
     * Stores the bytes under a new name starting with {@code prefijo}.
     *
     * @param datos     image bytes
     * @param prefijo   name prefix
     * @param extension file extension
     * @return the new name
     * @throws PersistenciaException if the storage fails
     */
    String guardar(byte[] datos, String prefijo, String extension) throws PersistenciaException;

    /**
     * Reads a stored photo.
     *
     * @param nombre stored name
     * @return the bytes, or {@code null} if it does not exist
     * @throws PersistenciaException if the storage fails
     */
    byte[] leer(String nombre) throws PersistenciaException;
}
