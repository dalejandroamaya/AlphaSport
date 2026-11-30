package alphasport.persistence;

import java.util.List;

/**
 * The active championships; there may be several at once, each with its owner. It hands out a
 * {@link RepositorioCampeonato} bound to each one, so storing one never touches another. The real version is
 * {@link alphasport.persistence.postgres.PostgresRepositorioCampeonatos}; the memory one is for the tests.
 */
public interface RepositorioCampeonatos {

    /**
     * An active championship.
     *
     * @param codigo      championship code
     * @param propietario owning organizer id ({@code 0} = no owner)
     * @param organizador owner display name, or {@code null} without owner
     */
    record Activo(String codigo, int propietario, String organizador) {
    }

    /**
     * Lists the active championships, oldest first.
     *
     * @return the active championships
     * @throws PersistenciaException if the storage fails
     */
    List<Activo> activos() throws PersistenciaException;

    /**
     * Opens the repository bound to the active championship with that code.
     *
     * @param codigo championship code
     * @return the repository; its {@code cargar()} is empty if the championship does not exist
     */
    RepositorioCampeonato abrir(String codigo);

    /**
     * Opens a repository for a championship that does not exist yet; the first store creates it.
     *
     * @return the repository
     */
    RepositorioCampeonato nuevo();

    /**
     * Lets an organizer take an active championship without owner; one that already has an owner is unchanged.
     *
     * @param codigo      championship code
     * @param propietario organizer id
     * @return {@code true} if the organizer took it
     * @throws PersistenciaException if the storage fails
     */
    boolean tomar(String codigo, int propietario) throws PersistenciaException;
}
