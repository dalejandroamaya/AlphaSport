package alphasport.service;

import alphasport.model.Campeonato;
import alphasport.model.Equipo;
import alphasport.model.Jugador;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Squad rules that apply to the whole championship: document format, a minimum squad to start, and one document
 * number per player across all teams. The database also enforces uniqueness with the
 * {@code jugadores_documento_unico} constraint.
 */
public final class ReglasPlantilla {

    private ReglasPlantilla() {
    }

    /**
     * Cleans a document as it is stored: trimmed and with single spaces between its parts.
     *
     * @param documento document as typed
     * @return the cleaned document, or {@code ""} for {@code null}
     */
    public static String limpiarDocumento(String documento) {
        return documento == null ? "" : documento.trim().replaceAll("\\s+", " ");
    }

    /** Players each team needs to start the championship: a full starting eleven. */
    public static final int MINIMO_JUGADORES = 11;

    /**
     * Explains why a document is invalid. A valid document is empty (the person has none) or 5 to 12 digits;
     * spaces and dots used as separators do not count.
     *
     * @param documento document as typed
     * @return the problem, or {@code null} if it is valid
     */
    public static String problemaDocumento(String documento) {
        String d = documento == null ? "" : documento.replaceAll("[\\s.]", "");
        if (d.isEmpty() || d.matches("\\d{5,12}")) {
            return null;
        }
        return d.matches(".*\\D.*") ? "debe tener solo números, sin letras ni signos" : "debe tener de 5 a 12 dígitos";
    }

    /**
     * Returns a valid document as it is stored: digits only.
     *
     * @param documento document as typed
     * @return the document without spaces or dots
     */
    public static String soloDigitos(String documento) {
        return documento == null ? "" : documento.replaceAll("[\\s.]", "");
    }

    /**
     * Checks that the documents of the coach and every player are numeric; duplicates are checked by
     * {@link #validarDocumentos}.
     *
     * @param dt        coach, or {@code null}
     * @param plantilla squad to check
     * @throws ReglaNegocioException naming the first invalid document
     */
    public static void validarFormatoDocumentos(alphasport.model.DirectorTecnico dt, List<Jugador> plantilla) {
        if (dt != null) {
            String p = problemaDocumento(dt.getDocumento());
            if (p != null) {
                throw new ReglaNegocioException("El documento del director técnico " + p + ".");
            }
        }
        for (Jugador j : plantilla) {
            String p = problemaDocumento(j.getDocumento());
            if (p != null) {
                throw new ReglaNegocioException("El documento de " + describir(j) + " " + p + ".");
            }
        }
    }

    /**
     * Checks that every active team has at least {@link #MINIMO_JUGADORES} players, enough for its starting eleven.
     *
     * @param c championship about to start
     * @throws ReglaNegocioException naming the first team with too few players
     */
    public static void validarParaIniciar(Campeonato c) {
        for (Equipo e : c.getEquiposActivos()) {
            int n = e.getJugadores().size();
            if (n < MINIMO_JUGADORES) {
                throw new ReglaNegocioException("«" + e.getNombreEquipo() + "» tiene " + (n == 0 ? "0 jugadores" : n == 1 ? "1 jugador" : n + " jugadores")
                        + ". Cada equipo necesita al menos " + MINIMO_JUGADORES + " para iniciar el campeonato (su XI titular). Complete la plantilla en «Equipos».");
            }
        }
    }

    /**
     * Normalizes a document for comparison: no spaces and upper case, so {@code 12 345} and {@code 12345} match.
     *
     * @param documento document as stored
     * @return the comparison key, or {@code ""} if the player has no document (several players may lack one)
     */
    public static String claveDocumento(String documento) {
        return documento == null ? "" : documento.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    /**
     * Checks the squad about to be saved for a team: no document repeats inside it or with the players of the
     * other teams of the championship.
     *
     * @param c         championship
     * @param equipo    team being saved, or {@code null} for a new team
     * @param plantilla squad to save
     * @throws ReglaNegocioException naming the repeated document and who owns it
     */
    public static void validarDocumentos(Campeonato c, Equipo equipo, List<Jugador> plantilla) {
        Map<String, String> enUso = new HashMap<>();
        for (Equipo otro : c.getEquipos()) {
            if (otro == equipo) {
                continue;
            }
            for (Jugador j : otro.getJugadores()) {
                String clave = claveDocumento(j.getDocumento());
                if (!clave.isEmpty()) {
                    enUso.putIfAbsent(clave, describir(j) + " de " + otro.getNombreEquipo());
                }
            }
        }
        Map<String, Jugador> enPlantilla = new HashMap<>();
        for (Jugador j : plantilla) {
            String clave = claveDocumento(j.getDocumento());
            if (clave.isEmpty()) {
                continue;
            }
            if (enUso.containsKey(clave)) {
                throw new ReglaNegocioException("El documento " + limpiarDocumento(j.getDocumento()) + " de " + j.getNombre()
                        + " ya está registrado: es de " + enUso.get(clave) + ". Revise el número.");
            }
            Jugador repetido = enPlantilla.putIfAbsent(clave, j);
            if (repetido != null) {
                throw new ReglaNegocioException("El documento " + limpiarDocumento(j.getDocumento()) + " está repetido en la plantilla: "
                        + describir(repetido) + " y " + describir(j) + ". Cada jugador debe tener su propio documento.");
            }
        }
    }

    /**
     * Collects the normalized documents of every player of the championship.
     *
     * @param c championship
     * @return the documents in use
     */
    public static Set<String> documentosEnUso(Campeonato c) {
        Set<String> claves = new java.util.HashSet<>();
        c.getEquipos().forEach(e -> e.getJugadores().forEach(j -> claves.add(claveDocumento(j.getDocumento()))));
        claves.remove("");
        return claves;
    }

    private static String describir(Jugador j) {
        return "#" + j.getDorsal() + " " + j.getNombre();
    }
}
