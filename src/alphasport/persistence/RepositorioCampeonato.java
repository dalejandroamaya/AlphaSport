package alphasport.persistence;

import alphasport.model.Campeonato;
import java.util.List;
import java.util.Optional;

/**
 * Storage of one active {@link Campeonato}. The program uses PostgreSQL
 * ({@link alphasport.persistence.postgres.PostgresRepositorioCampeonato}); the file version remains for the tests
 * and for moving older data into the database. {@link RepositorioCampeonatos} hands out one per championship.
 */
public interface RepositorioCampeonato {

    /**
     * Stores the championship.
     *
     * @param campeonato championship to store
     * @throws PersistenciaException if the storage fails
     */
    void guardar(Campeonato campeonato) throws PersistenciaException;

    /**
     * Stores {@code nuevo} in place of the active championship. With {@code archivarAnterior} the previous one
     * moves to the history as stored, with its ids (the history's copy is swapped for the original), so whatever
     * points at its players and matches stays valid; otherwise the previous one is discarded.
     *
     * @param nuevo            championship that replaces the active one
     * @param archivarAnterior whether to archive the previous one
     * @throws PersistenciaException if the storage fails
     */
    default void reemplazar(Campeonato nuevo, boolean archivarAnterior) throws PersistenciaException {
        // With files, the history keeps its own copy.
        guardar(nuevo);
    }

    /**
     * Loads the stored championship. Every version (database, file and memory) answers the same way: having no
     * championship is not an error.
     *
     * @return the championship, or empty if there is none
     * @throws PersistenciaException if the storage fails
     */
    Optional<Campeonato> cargar() throws PersistenciaException;

    /**
     * Tells whether a championship is stored, like {@code cargar().isPresent()} without reading all of it.
     *
     * @return {@code true} if one is stored
     * @throws PersistenciaException if the storage fails
     */
    boolean existe() throws PersistenciaException;

    /**
     * Deletes the stored championship.
     *
     * @throws PersistenciaException if the storage fails
     */
    void eliminar() throws PersistenciaException;

    /**
     * Ends the championship: it goes to the history and stops being active. By default a copy is archived and the
     * championship deleted; PostgreSQL moves it to the history as it is, with its ids.
     *
     * @param historial  history storage
     * @param campeonato championship to archive
     * @throws PersistenciaException if the storage fails
     */
    default void archivarEn(RepositorioHistorial historial, Campeonato campeonato) throws PersistenciaException {
        historial.archivar(campeonato);
        eliminar();
    }

    /**
     * Tells whether another program stored changes since this one last read or stored.
     *
     * @return {@code true} if the loaded data is stale
     * @throws PersistenciaException if the storage fails
     */
    default boolean desactualizado() throws PersistenciaException {
        return false;
    }

    /**
     * Stores the computed ratings of a match.
     *
     * @param idPartido match id
     * @param notas     ratings, or an empty list when the match has none any more
     * @throws PersistenciaException if the storage fails
     */
    default void guardarNotas(int idPartido, List<NotaJugador> notas) throws PersistenciaException {
        // Without a database the ratings are computed when queried.
    }
}
