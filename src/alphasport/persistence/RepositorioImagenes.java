package alphasport.persistence;

/**
 * Storage of news images. It is separate from {@link RepositorioNoticias}: the news and their images may live in
 * different places, and code that only reads news need not know how to store files.
 */
public interface RepositorioImagenes {

    /**
     * Stores the bytes under a new name, the one recorded in the news item's image field.
     *
     * @param datos     image bytes
     * @param extension file extension
     * @return the new name
     * @throws PersistenciaException if the storage fails
     */
    String guardar(byte[] datos, String extension) throws PersistenciaException;

    /**
     * Reads an image.
     *
     * @param nombre stored name
     * @return the bytes, or {@code null} if it does not exist
     * @throws PersistenciaException if the storage fails
     */
    byte[] leer(String nombre) throws PersistenciaException;

    /**
     * Deletes an image; a missing one is ignored.
     *
     * @param nombre stored name
     * @throws PersistenciaException if the storage fails
     */
    void eliminar(String nombre) throws PersistenciaException;
}
