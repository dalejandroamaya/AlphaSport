package alphasport.model;

/**
 * Head coach of an {@link Equipo}, a {@link Persona} with a nationality.
 */
public class DirectorTecnico extends Persona {

    private static final long serialVersionUID = 1L;

    private String nacionalidad;

    public DirectorTecnico() {
    }

    /**
     * Creates a head coach.
     *
     * @param nombre       full name
     * @param documento    identity document
     * @param nacionalidad nationality
     */
    public DirectorTecnico(String nombre, String documento, String nacionalidad) {
        super(nombre, documento);
        this.nacionalidad = nacionalidad;
    }

    public String getNacionalidad() {
        return nacionalidad;
    }

    public void setNacionalidad(String nacionalidad) {
        this.nacionalidad = nacionalidad;
    }

    @Override
    public String getRol() {
        return "Director tecnico";
    }
}
