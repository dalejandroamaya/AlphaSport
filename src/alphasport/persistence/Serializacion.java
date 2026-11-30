package alphasport.persistence;

import alphasport.model.Campeonato;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

/**
 * Turns a {@link Campeonato} into bytes and back with Java serialization; used for backups, file storage and
 * deep copies.
 */
public final class Serializacion {

    private Serializacion() {
    }

    /**
     * Serializes a championship.
     *
     * @param campeonato championship to convert
     * @return the bytes
     * @throws PersistenciaException if it cannot be serialized
     */
    public static byte[] aBytes(Campeonato campeonato) throws PersistenciaException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream salida = new ObjectOutputStream(bytes)) {
            salida.writeObject(campeonato);
        } catch (IOException e) {
            throw new PersistenciaException("No se pudo convertir el campeonato", e);
        }
        return bytes.toByteArray();
    }

    /**
     * Reads a championship from bytes.
     *
     * @param datos serialized championship
     * @return the championship
     * @throws PersistenciaException if the bytes are not an AlphaSport backup or are damaged
     */
    public static Campeonato desdeBytes(byte[] datos) throws PersistenciaException {
        try (ObjectInputStream entrada = new ObjectInputStream(new ByteArrayInputStream(datos))) {
            return (Campeonato) entrada.readObject();
        } catch (IOException | ClassNotFoundException | ClassCastException e) {
            throw new PersistenciaException("Ese archivo no es una copia de seguridad de AlphaSport o está dañado. Elija un archivo .dat guardado con «Guardar copia de seguridad».", e);
        }
    }

    /**
     * Returns a deep copy of a championship.
     *
     * @param original championship to copy
     * @return the independent copy
     * @throws PersistenciaException if it cannot be serialized
     */
    public static Campeonato copiaProfunda(Campeonato original) throws PersistenciaException {
        return desdeBytes(aBytes(original));
    }
}
