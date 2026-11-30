package alphasport.persistence;

import alphasport.model.Noticia;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * News stored in {@code datos/noticias.dat}, with images in {@code datos/imagenes/} through
 * {@link ImagenesEnDisco}. It is the format used before PostgreSQL, kept so that data can be moved into the
 * database.
 */
public class ArchivoRepositorioNoticias extends RepositorioNoticiasEnMemoria {

    private final Path archivo;

    /**
     * Creates the repository and reads the file, if any.
     *
     * @param carpetaDatos data folder
     * @throws PersistenciaException if the file cannot be read
     */
    public ArchivoRepositorioNoticias(Path carpetaDatos) throws PersistenciaException {
        this.archivo = carpetaDatos.resolve("noticias.dat");
        noticias.addAll(leer());
    }

    /**
     * Lists every news item in the file, approved or not, in creation order.
     *
     * @return the news
     */
    public List<Noticia> todas() {
        return List.copyOf(noticias);
    }

    @Override
    protected void alCambiar() throws PersistenciaException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream salida = new ObjectOutputStream(bytes)) {
            salida.writeObject(new ArrayList<>(noticias));
            salida.flush();
            Files.createDirectories(archivo.getParent());
            Files.write(archivo, bytes.toByteArray());
        } catch (IOException e) {
            throw new PersistenciaException("No se pudo guardar " + archivo, e);
        }
    }

    @SuppressWarnings("unchecked")
    private List<Noticia> leer() throws PersistenciaException {
        if (!Files.exists(archivo)) {
            return new ArrayList<>();
        }
        try (ObjectInputStream entrada = new LectorConRolesAnteriores(new ByteArrayInputStream(Files.readAllBytes(archivo)))) {
            return (List<Noticia>) entrada.readObject();
        } catch (IOException | ClassNotFoundException | ClassCastException e) {
            throw new PersistenciaException("No se pudo leer " + archivo, e);
        }
    }

    /** Every name the role had in a file: those from before account sign-up and the current ones. */
    enum RolGuardado {
        ADMINISTRADOR, VISITANTE, ORGANIZADOR, AFICIONADO
    }

    /**
     * Reads the news role as {@link RolGuardado}, so an old file with {@code ADMINISTRADOR} or {@code VISITANTE}
     * does not fail now that {@link alphasport.model.Rol} lacks those constants. {@code Noticia.readObject} then
     * converts it to the current role by name.
     */
    private static final class LectorConRolesAnteriores extends ObjectInputStream {

        LectorConRolesAnteriores(java.io.InputStream entrada) throws IOException {
            super(entrada);
        }

        @Override
        protected java.io.ObjectStreamClass readClassDescriptor() throws IOException, ClassNotFoundException {
            java.io.ObjectStreamClass leida = super.readClassDescriptor();
            return leida.getName().equals(alphasport.model.Rol.class.getName())
                    ? java.io.ObjectStreamClass.lookup(RolGuardado.class) : leida;
        }
    }
}
