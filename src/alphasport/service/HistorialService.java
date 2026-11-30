package alphasport.service;

import alphasport.model.Campeonato;
import alphasport.persistence.PersistenciaException;
import alphasport.persistence.Serializacion;
import java.util.List;

/**
 * History and backups of the championship in {@link ContextoCampeonato}: archiving the active championship,
 * listing and deleting archived ones, producing or opening a backup and exporting the history as text through
 * {@link ReporteService}.
 */
public class HistorialService {

    private final ContextoCampeonato ctx;

    /**
     * Creates the service on the shared championship context.
     *
     * @param ctx context of the active championship
     */
    public HistorialService(ContextoCampeonato ctx) {
        this.ctx = ctx;
    }

    /**
     * Saves a copy of the active championship in the history if it already has played matches.
     *
     * @throws PersistenciaException if the storage rejects a write
     */
    public void archivarActual() throws PersistenciaException {
        ctx.archivar();
    }

    /**
     * Lists the archived championships.
     *
     * @return the championships of the history
     * @throws ReglaNegocioException with code {@code CONEXION} if the storage cannot be read
     */
    public List<Campeonato> listar() {
        try {
            return ctx.repositorioHistorial().listar();
        } catch (PersistenciaException e) {
            throw new ReglaNegocioException("CONEXION", e.getMessage());
        }
    }

    /**
     * Deletes an archived championship.
     *
     * @param codigo championship code
     * @throws ReglaNegocioException if it is not in the history
     * @throws PersistenciaException if the storage rejects the deletion
     */
    public void eliminarDelHistorial(String codigo) throws PersistenciaException {
        if (!ctx.repositorioHistorial().eliminar(codigo)) {
            throw new ReglaNegocioException("No se encontró ese campeonato en el historial.");
        }
    }

    /**
     * Serializes the active championship as a backup; it contains no accounts, emails or passwords.
     *
     * @return the backup bytes
     * @throws ReglaNegocioException if there is no championship
     * @throws PersistenciaException if it cannot be serialized
     */
    public byte[] respaldo() throws PersistenciaException {
        ctx.exigirCampeonato();
        return Serializacion.aBytes(ctx.campeonato());
    }

    /**
     * Opens a backup as the active championship; the previous one is archived if it had played matches.
     *
     * @param datos backup bytes
     * @throws PersistenciaException if the backup is invalid or cannot be saved
     */
    public void abrirRespaldo(byte[] datos) throws PersistenciaException {
        Campeonato abierto = Serializacion.desdeBytes(datos);
        ctx.reemplazarPor(abierto);
    }

    /**
     * Builds the plain-text history report of the active championship.
     *
     * @return the report text
     * @throws ReglaNegocioException if there is no championship
     */
    public String textoHistorial() {
        ctx.exigirCampeonato();
        return new ReporteService().historial(ctx.motor());
    }
}
