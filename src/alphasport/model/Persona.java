package alphasport.model;

import java.io.Serializable;

/**
 * Base class of the people who belong to an {@link Equipo}: {@link Jugador} and {@link DirectorTecnico}.
 */
public abstract class Persona implements Serializable {

    private static final long serialVersionUID = 1L;

    private String nombre;
    private String documento;

    public Persona() {
    }

    /**
     * Creates a person.
     *
     * @param nombre    full name
     * @param documento identity document
     */
    public Persona(String nombre, String documento) {
        this.nombre = nombre;
        this.documento = documento;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getDocumento() {
        return documento;
    }

    public void setDocumento(String documento) {
        this.documento = documento;
    }

    /**
     * Returns the role of this person within the team.
     *
     * @return the role name
     */
    public abstract String getRol();

    @Override
    public String toString() {
        return getRol() + ": " + nombre;
    }
}
