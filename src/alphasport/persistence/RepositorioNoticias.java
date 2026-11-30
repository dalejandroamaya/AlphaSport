package alphasport.persistence;

import alphasport.model.Comentario;
import alphasport.model.Noticia;
import java.util.List;
import java.util.Optional;

/**
 * Storage of news and their comments; images go to a {@link RepositorioImagenes}. The program uses PostgreSQL
 * ({@link alphasport.persistence.postgres.PostgresRepositorioNoticias}); the memory and file versions remain for
 * the tests and for moving older data into the database.
 */
public interface RepositorioNoticias {

    /**
     * Lists the approved news of a championship plus the general ones, newest first, with their comments.
     *
     * @param campeonato championship code, or {@code null} for all
     * @return the published news
     * @throws PersistenciaException if the storage fails
     */
    List<Noticia> publicadas(String campeonato) throws PersistenciaException;

    /**
     * Lists the news awaiting moderation of a championship plus the general ones, newest first.
     *
     * @param campeonato championship code, or {@code null} for all
     * @return the pending news
     * @throws PersistenciaException if the storage fails
     */
    List<Noticia> pendientes(String campeonato) throws PersistenciaException;

    /**
     * Lists every approved news item of any championship.
     *
     * @return the published news
     * @throws PersistenciaException if the storage fails
     */
    default List<Noticia> publicadas() throws PersistenciaException {
        return publicadas(null);
    }

    /**
     * Lists every news item awaiting moderation, of any championship.
     *
     * @return the pending news
     * @throws PersistenciaException if the storage fails
     */
    default List<Noticia> pendientes() throws PersistenciaException {
        return pendientes(null);
    }

    /**
     * Tells whether a news item shows in a championship: it belongs to it or is general.
     *
     * @param n          the news item
     * @param campeonato championship code, or {@code null} for all
     * @return {@code true} if it shows there
     */
    static boolean delCampeonato(Noticia n, String campeonato) {
        return campeonato == null || n.getCampeonato() == null || campeonato.equals(n.getCampeonato());
    }

    /**
     * Finds a news item with its comments.
     *
     * @param id news id
     * @return the news item, or empty if it does not exist
     * @throws PersistenciaException if the storage fails
     */
    Optional<Noticia> buscar(int id) throws PersistenciaException;

    /**
     * Stores a new news item and sets its id.
     *
     * @param noticia news item to store
     * @throws PersistenciaException if the storage fails
     */
    void insertar(Noticia noticia) throws PersistenciaException;

    /**
     * Stores the title, body, image and approval of an existing news item.
     *
     * @param noticia news item to update
     * @throws PersistenciaException if the storage fails
     */
    void actualizar(Noticia noticia) throws PersistenciaException;

    /**
     * Deletes a news item with its comments.
     *
     * @param id news id
     * @throws PersistenciaException if the storage fails
     */
    void eliminar(int id) throws PersistenciaException;

    /**
     * Stores a new comment and sets its id.
     *
     * @param idNoticia  news id
     * @param comentario comment to store
     * @throws PersistenciaException if the storage fails
     */
    void insertarComentario(int idNoticia, Comentario comentario) throws PersistenciaException;

    /**
     * Deletes a comment; a missing news item or comment is not an error.
     *
     * @param idNoticia    news id
     * @param idComentario comment id
     * @return {@code false} if the news item or comment does not exist
     * @throws PersistenciaException if the storage fails
     */
    boolean eliminarComentario(int idNoticia, int idComentario) throws PersistenciaException;

    /**
     * Tells whether an image belongs to a published news item, or to any one with {@code incluirPendientes}.
     *
     * @param nombre            image name
     * @param incluirPendientes whether pending news count
     * @return {@code true} if the image may be shown
     * @throws PersistenciaException if the storage fails
     */
    boolean imagenVisible(String nombre, boolean incluirPendientes) throws PersistenciaException;
}
