package alphasport.persistence;

import alphasport.model.Campeonato;
import java.util.List;

/**
 * Storage of archived championships, the source of the history and the honours table.
 */
public interface RepositorioHistorial {

    /**
     * Archives a championship.
     *
     * @param campeonato championship to archive
     * @throws PersistenciaException if the storage fails
     */
    void archivar(Campeonato campeonato) throws PersistenciaException;

    /**
     * Lists the archived championships.
     *
     * @return the archived championships
     * @throws PersistenciaException if the storage fails
     */
    List<Campeonato> listar() throws PersistenciaException;

    /**
     * Deletes an archived championship.
     *
     * @param codigo championship code
     * @return {@code true} if it existed
     * @throws PersistenciaException if the storage fails
     */
    boolean eliminar(String codigo) throws PersistenciaException;
}
