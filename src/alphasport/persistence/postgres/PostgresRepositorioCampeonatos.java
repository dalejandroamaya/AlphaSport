package alphasport.persistence.postgres;

import alphasport.persistence.PersistenciaException;
import alphasport.persistence.RepositorioCampeonato;
import alphasport.persistence.RepositorioCampeonatos;
import java.util.List;

/**
 * PostgreSQL implementation of {@link RepositorioCampeonatos}: the active championships are the
 * {@code torneos} rows with status {@code ACTUAL}, each with its owner ({@code propietario_id}). Every
 * championship is opened through its own {@link PostgresRepositorioCampeonato} bound to its row.
 */
public class PostgresRepositorioCampeonatos implements RepositorioCampeonatos {

    private final ConexionDB conexion;
    private final TorneoDAO torneos = new TorneoDAO();

    /**
     * Creates the repository on the given connection.
     *
     * @param conexion database connection
     */
    public PostgresRepositorioCampeonatos(ConexionDB conexion) {
        this.conexion = conexion;
    }

    @Override
    public List<Activo> activos() throws PersistenciaException {
        return conexion.ejecutar(con -> torneos.activos(con).stream()
                .map(a -> new Activo(a.codigo(), a.propietario(), a.organizador())).toList());
    }

    @Override
    public RepositorioCampeonato abrir(String codigo) {
        return PostgresRepositorioCampeonato.de(conexion, codigo);
    }

    @Override
    public RepositorioCampeonato nuevo() {
        return PostgresRepositorioCampeonato.nuevo(conexion);
    }

    @Override
    public boolean tomar(String codigo, int propietario) throws PersistenciaException {
        return conexion.ejecutar(con -> torneos.tomar(con, codigo, propietario));
    }
}
