package alphasport.ui.escritorio;

import java.util.prefs.Preferences;

/**
 * Last championship each fan followed on this computer, kept in the Windows user preferences like
 * {@link Dispositivo}, so the same one opens on the next sign-in. It is only a convenience: without preferences
 * nothing is remembered and nothing fails. The web does the same with {@code localStorage}.
 */
final class CampeonatoSeguido {

    private static final String PREFIJO = "seguido.";

    private CampeonatoSeguido() {
    }

    /**
     * Returns the championship the user was following.
     *
     * @param usuario username
     * @return the championship code, or {@code null} if none
     */
    static String de(String usuario) {
        try {
            return Preferences.userNodeForPackage(CampeonatoSeguido.class).get(PREFIJO + usuario, null);
        } catch (RuntimeException e) {
            // Without preferences, as if there were none.
            return null;
        }
    }

    /**
     * Remembers the championship for the user.
     *
     * @param usuario username
     * @param codigo  championship code, or {@code null} to forget it
     */
    static void recordar(String usuario, String codigo) {
        try {
            Preferences p = Preferences.userNodeForPackage(CampeonatoSeguido.class);
            if (codigo == null) {
                p.remove(PREFIJO + usuario);
            } else if (!codigo.equals(p.get(PREFIJO + usuario, null))) {
                p.put(PREFIJO + usuario, codigo);
            }
        } catch (RuntimeException e) {
            // Without preferences nothing is remembered.
        }
    }
}
