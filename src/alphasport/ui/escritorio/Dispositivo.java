package alphasport.ui.escritorio;

import java.util.UUID;
import java.util.prefs.Preferences;

/**
 * [REQ-07] Anonymous id of this computer for the public votes. It is created at random the first time and kept in
 * the Windows user preferences (not in {@code datos/}), so it stays the same across restarts and championships.
 * It holds no personal data.
 */
final class Dispositivo {

    private static final String CLAVE = "dispositivo";
    private static String id;

    private Dispositivo() {
    }

    /**
     * Returns this computer's device id, creating it the first time.
     *
     * @return the device id
     */
    static synchronized String id() {
        if (id == null) {
            try {
                Preferences preferencias = Preferences.userNodeForPackage(Dispositivo.class);
                id = preferencias.get(CLAVE, null);
                if (id == null || !id.matches("[A-Za-z0-9-]{8,64}")) {
                    id = UUID.randomUUID().toString();
                    preferencias.put(CLAVE, id);
                }
            } catch (RuntimeException | Error e) {
                // Without preferences it lasts only while the program is open.
                id = UUID.randomUUID().toString();
            }
        }
        return id;
    }
}