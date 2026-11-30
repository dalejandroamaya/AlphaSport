package alphasport.persistence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * {@link RepositorioFotos} that keeps player photos and crests in {@code datos/imagenes}, the same folder as the
 * news images. Removing a photo does not delete the file, since a history championship that copied the same team
 * may still use it.
 */
public class ArchivoRepositorioFotos implements RepositorioFotos {

    private final Path carpeta;

    /**
     * Creates the repository.
     *
     * @param carpetaDatos data folder
     */
    public ArchivoRepositorioFotos(Path carpetaDatos) {
        this.carpeta = carpetaDatos.resolve("imagenes");
    }

    @Override
    public String guardar(byte[] datos, String prefijo, String extension) throws PersistenciaException {
        String nombre = prefijo + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12) + "." + extension;
        try {
            Files.createDirectories(carpeta);
            Files.write(carpeta.resolve(nombre), datos);
        } catch (IOException e) {
            throw new PersistenciaException("No se pudo guardar la foto", e);
        }
        return nombre;
    }

    @Override
    public byte[] leer(String nombre) throws PersistenciaException {
        if (nombre == null || nombre.isBlank()) {
            return null;
        }
        Path ruta = carpeta.resolve(nombre).normalize();
        if (!ruta.startsWith(carpeta.normalize()) || !Files.isRegularFile(ruta)) {
            // No «../» paths and no missing files.
            return null;
        }
        try {
            return Files.readAllBytes(ruta);
        } catch (IOException e) {
            throw new PersistenciaException("No se pudo leer la foto", e);
        }
    }
}
