package alphasport.model;

/**
 * Player of an {@link Equipo}: a {@link Persona} with shirt number, position, photo and a person code that follows
 * them across seasons and history copies. {@link #POR_LINEA} orders a squad from goalkeeper to attack.
 */
public class Jugador extends Persona {

    private static final long serialVersionUID = 1L;

    /** Specific positions grouped by line, as used across football; the first item of each group is the line. */
    public static final String[][] GRUPOS_POSICIONES = {
        {"Portería", "Portero"},
        {"Defensa", "Defensa central", "Líbero", "Lateral derecho", "Lateral izquierdo", "Carrilero derecho", "Carrilero izquierdo"},
        {"Mediocampo", "Mediocampista defensivo", "Mediocampista central", "Interior derecho", "Interior izquierdo",
            "Volante derecho", "Volante izquierdo", "Mediocampista ofensivo"},
        {"Ataque", "Mediapunta", "Extremo derecho", "Extremo izquierdo", "Segundo delantero", "Delantero centro"}
    };

    /** Every specific position of {@link #GRUPOS_POSICIONES}, without the line names. */
    public static final String[] POSICIONES = java.util.Arrays.stream(GRUPOS_POSICIONES)
            .flatMap(g -> java.util.Arrays.stream(g).skip(1)).toArray(String[]::new);

    /** Line of a position outside the catalog; it goes at the end of the squad. */
    public static final int SIN_LINEA = GRUPOS_POSICIONES.length;

    /**
     * Natural squad order: goalkeeper, defense, midfield and attack (the order of {@link #GRUPOS_POSICIONES}), then
     * by shirt number and name within each line.
     */
    public static final java.util.Comparator<Jugador> POR_LINEA = java.util.Comparator.comparingInt(Jugador::getLinea)
            .thenComparingInt(Jugador::getDorsal)
            .thenComparing(j -> j.getNombre() == null ? "" : j.getNombre(), String.CASE_INSENSITIVE_ORDER);

    /**
     * Returns the line of a position by {@link #GRUPOS_POSICIONES}, ignoring case and surrounding spaces.
     *
     * @param posicion position name
     * @return {@code 0} goalkeeper, {@code 1} defense, {@code 2} midfield, {@code 3} attack, or {@link #SIN_LINEA}
     *         if it is not in the catalog
     */
    public static int lineaDe(String posicion) {
        String buscada = posicion == null ? "" : posicion.trim();
        for (int g = 0; g < GRUPOS_POSICIONES.length; g++) {
            for (int k = 1; k < GRUPOS_POSICIONES[g].length; k++) {
                if (GRUPOS_POSICIONES[g][k].equalsIgnoreCase(buscada)) {
                    return g;
                }
            }
        }
        return SIN_LINEA;
    }

    // Stays the same when the shirt number is edited; cards refer to it.
    private int id;
    private int dorsal;
    private String posicion;
    // ID-style photo name; null or "" means no photo («NN» is shown).
    private String foto;
    // The same person across seasons and history copies. A UUID, so a backup from another database is never
    // mistaken for someone here.
    private String codigoPersona = nuevoCodigo();

    public Jugador() {
    }

    /**
     * Creates a player with a new person code.
     *
     * @param nombre    full name
     * @param documento identity document
     * @param dorsal    shirt number
     * @param posicion  position name
     */
    public Jugador(String nombre, String documento, int dorsal, String posicion) {
        super(nombre, documento);
        this.dorsal = dorsal;
        this.posicion = posicion;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getDorsal() {
        return dorsal;
    }

    public void setDorsal(int dorsal) {
        this.dorsal = dorsal;
    }

    public String getPosicion() {
        return posicion;
    }

    public void setPosicion(String posicion) {
        this.posicion = posicion;
    }

    /**
     * Returns the line of this player's position.
     *
     * @return the line, as {@link #lineaDe(String)} computes it
     */
    public int getLinea() {
        return lineaDe(posicion);
    }

    /**
     * Returns the player's ID-style photo name.
     *
     * @return the name, or {@code ""} without photo
     */
    public String getFoto() {
        return foto == null ? "" : foto;
    }

    public void setFoto(String foto) {
        this.foto = foto == null ? "" : foto;
    }

    /**
     * Returns the person code, a UUID that survives season changes and edits.
     *
     * @return the person code
     */
    public String getCodigoPersona() {
        return codigoPersona;
    }

    /**
     * Sets the person code; {@code null} or blank makes this a new person.
     *
     * @param codigoPersona person code
     */
    public void setCodigoPersona(String codigoPersona) {
        this.codigoPersona = codigoPersona == null || codigoPersona.isBlank() ? nuevoCodigo() : codigoPersona;
    }

    /**
     * Creates a new random person code.
     *
     * @return a UUID text
     */
    public static String nuevoCodigo() {
        return java.util.UUID.randomUUID().toString();
    }

    /**
     * Reads a player and gives a new person code to players from older files, which lack it.
     *
     * @param in serialized input
     * @throws java.io.IOException    if the file cannot be read
     * @throws ClassNotFoundException if a stored class is missing
     */
    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (codigoPersona == null || codigoPersona.isBlank()) {
            codigoPersona = nuevoCodigo();
        }
    }

    @Override
    public String getRol() {
        return "Jugador";
    }

    @Override
    public String toString() {
        return "#" + dorsal + " " + getNombre() + " (" + posicion + ")";
    }
}
