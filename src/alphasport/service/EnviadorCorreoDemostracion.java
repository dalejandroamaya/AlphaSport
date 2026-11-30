package alphasport.service;

import java.util.function.BiConsumer;

/**
 * Demo {@link EnviadorCorreo} that sends no email: it prints the code on the server console and, if the desktop
 * registered a listener, passes it on to be shown in a dialog. It allows testing the verification without a
 * mail library or account.
 */
public class EnviadorCorreoDemostracion implements EnviadorCorreo {

    // Set by the desktop to show the code in a dialog; the web does not use it.
    private static volatile BiConsumer<String, String> avisoEscritorio;

    /**
     * Registers the desktop listener that shows each code.
     *
     * @param aviso receives the email and the code
     */
    public static void alEnviar(BiConsumer<String, String> aviso) {
        avisoEscritorio = aviso;
    }

    @Override
    public void enviarCodigo(String correo, String codigo) {
        System.out.println("[MODO DEMOSTRACIÓN] Código para verificar " + correo + ": " + codigo + " (vence en 15 minutos)");
        BiConsumer<String, String> aviso = avisoEscritorio;
        if (aviso != null) {
            aviso.accept(correo, codigo);
        }
    }

    @Override
    public boolean esDemostracion() {
        return true;
    }
}
