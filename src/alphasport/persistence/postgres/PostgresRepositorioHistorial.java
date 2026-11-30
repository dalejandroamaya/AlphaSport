package alphasport.persistence.postgres;

import alphasport.model.Campeonato;
import alphasport.persistence.PersistenciaException;
import alphasport.persistence.RepositorioHistorial;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * PostgreSQL implementation of {@link RepositorioHistorial}: each archived championship is a full copy stored
 * as a {@code torneos} row with status {@code ARCHIVADO}, written and read through {@link CampeonatoDAO}.
 */
public class PostgresRepositorioHistorial implements RepositorioHistorial {

    private final ConexionDB conexion;
    private final CampeonatoDAO campeonatos = new CampeonatoDAO();
    // Archived championships do not change: each one is read again only when its version changes.
    private final Map<TorneoDAO.Cabecera, Campeonato> leidos = new HashMap<>();

    /**
     * Creates the repository on the given connection.
     *
     * @param conexion database connection
     */
    public PostgresRepositorioHistorial(ConexionDB conexion) {
        this.conexion = conexion;
    }

    @Override
    public void archivar(Campeonato c) throws PersistenciaException {
        conexion.ejecutar(con -> {
            TorneoDAO.Cabecera anterior = buscar(con, c.getCodigo());
            int id;
            if (anterior == null) {
                id = campeonatos.torneos().insertar(con, c, TorneoDAO.ARCHIVADO);
            } else {
                id = anterior.id();
                campeonatos.torneos().avanzarVersion(con, id, anterior.version());
            }
            return campeonatos.escribir(con, id, c, new CampeonatoDAO.Huellas());
        });
    }

    @Override
    public List<Campeonato> listar() throws PersistenciaException {
        return conexion.ejecutar(con -> {
            List<TorneoDAO.Cabecera> archivados = campeonatos.torneos().archivados(con);
            leidos.keySet().retainAll(archivados);
            List<Campeonato> lista = new ArrayList<>();
            for (TorneoDAO.Cabecera t : archivados) {
                Campeonato c = leidos.get(t);
                if (c == null) {
                    c = campeonatos.leer(con, t.id());
                    leidos.put(t, c);
                }
                lista.add(c);
            }
            return lista;
        });
    }

    @Override
    public boolean eliminar(String codigo) throws PersistenciaException {
        return conexion.ejecutar(con -> {
            TorneoDAO.Cabecera t = buscar(con, codigo);
            return t != null && campeonatos.torneos().eliminar(con, t.id());
        });
    }

    private TorneoDAO.Cabecera buscar(java.sql.Connection con, String codigo) throws java.sql.SQLException {
        return campeonatos.torneos().archivados(con).stream().filter(t -> t.codigo().equals(codigo)).findFirst().orElse(null);
    }
}
