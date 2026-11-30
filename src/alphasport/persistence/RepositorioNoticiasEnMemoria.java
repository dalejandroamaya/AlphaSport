package alphasport.persistence;

import alphasport.model.Comentario;
import alphasport.model.Noticia;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * In-memory {@link RepositorioNoticias} for the automated tests; data is lost on exit.
 * {@link ArchivoRepositorioNoticias} extends it to persist to a file.
 */
public class RepositorioNoticiasEnMemoria implements RepositorioNoticias {

    /** The stored news, in creation order. */
    protected final List<Noticia> noticias = new ArrayList<>();
    private int siguienteNoticia = 1;
    private int siguienteComentario = 1;

    /**
     * Runs after every change; the file version stores the news here.
     *
     * @throws PersistenciaException if the change cannot be stored
     */
    protected void alCambiar() throws PersistenciaException {
        // Nothing to store in memory.
    }

    private static Comparator<Noticia> masRecientePrimero() {
        return Comparator.comparing(Noticia::getFecha).thenComparingInt(Noticia::getId).reversed();
    }

    @Override
    public List<Noticia> publicadas(String campeonato) {
        return noticias.stream().filter(n -> n.isAprobado() && RepositorioNoticias.delCampeonato(n, campeonato))
                .sorted(masRecientePrimero()).toList();
    }

    @Override
    public List<Noticia> pendientes(String campeonato) {
        return noticias.stream().filter(n -> !n.isAprobado() && RepositorioNoticias.delCampeonato(n, campeonato))
                .sorted(masRecientePrimero()).toList();
    }

    @Override
    public Optional<Noticia> buscar(int id) {
        return noticias.stream().filter(n -> n.getId() == id).findFirst();
    }

    @Override
    public void insertar(Noticia noticia) throws PersistenciaException {
        noticias.forEach(n -> siguienteNoticia = Math.max(siguienteNoticia, n.getId() + 1));
        noticia.setId(siguienteNoticia++);
        noticias.add(noticia);
        alCambiar();
    }

    @Override
    public void actualizar(Noticia noticia) throws PersistenciaException {
        noticias.replaceAll(n -> n.getId() == noticia.getId() ? noticia : n);
        alCambiar();
    }

    @Override
    public void eliminar(int id) throws PersistenciaException {
        noticias.removeIf(n -> n.getId() == id);
        alCambiar();
    }

    @Override
    public void insertarComentario(int idNoticia, Comentario comentario) throws PersistenciaException {
        noticias.forEach(n -> n.getComentarios().forEach(c -> siguienteComentario = Math.max(siguienteComentario, c.getId() + 1)));
        comentario.setId(siguienteComentario++);
        // As with the database foreign key, commenting on a missing news item is an error.
        buscar(idNoticia).orElseThrow(() -> new PersistenciaException("La noticia " + idNoticia + " no existe.", null)).getComentarios().add(comentario);
        alCambiar();
    }

    @Override
    public boolean eliminarComentario(int idNoticia, int idComentario) throws PersistenciaException {
        boolean quitado = buscar(idNoticia).map(n -> n.getComentarios().removeIf(c -> c.getId() == idComentario)).orElse(false);
        alCambiar();
        return quitado;
    }

    @Override
    public boolean imagenVisible(String nombre, boolean incluirPendientes) {
        return noticias.stream().anyMatch(n -> n.getImagenRuta().equals(nombre) && (n.isAprobado() || incluirPendientes));
    }
}
