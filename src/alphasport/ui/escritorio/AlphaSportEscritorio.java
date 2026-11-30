package alphasport.ui.escritorio;

import javafx.application.Application;

/**
 * Entry point of the desktop version (JavaFX). It is kept apart from the {@link Aplicacion} class, which extends
 * {@code Application}, so JavaFX also works when loaded from the classpath.
 */
public class AlphaSportEscritorio {

    /**
     * Launches the JavaFX application.
     *
     * @param args command-line arguments, passed to JavaFX
     */
    public static void main(String[] args) {
        Application.launch(Aplicacion.class, args);
    }
}
