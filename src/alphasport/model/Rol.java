package alphasport.model;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Account types. Each role is a set of {@link Permiso}, so the rule of who may do what lives here. On sign-up the
 * person picks one of the two.
 */
public enum Rol {
    /** Creates and manages tournaments (formerly «Administrador»). */
    ORGANIZADOR("Organizador", EnumSet.of(Permiso.VER, Permiso.GESTIONAR_CAMPEONATO, Permiso.MODERAR_NOTICIAS,
            Permiso.PROPONER_NOTICIA, Permiso.COMENTAR)),
    /** Sees results and news, comments, proposes news and votes (formerly «Visitante»). */
    AFICIONADO("Aficionado", EnumSet.of(Permiso.VER, Permiso.PROPONER_NOTICIA, Permiso.COMENTAR, Permiso.VOTAR_JUGADORES));

    private final String nombre;
    private final Set<Permiso> permisos;

    Rol(String nombre, Set<Permiso> permisos) {
        this.nombre = nombre;
        this.permisos = Collections.unmodifiableSet(permisos);
    }

    public String getNombre() {
        return nombre;
    }

    public Set<Permiso> getPermisos() {
        return permisos;
    }

    /**
     * Tells whether this role has the given permission.
     *
     * @param permiso permission to check
     * @return {@code true} if it has it
     */
    public boolean puede(Permiso permiso) {
        return permisos.contains(permiso);
    }

    /**
     * Tells whether the role may create, edit or delete data.
     *
     * @return {@code true} if it may, {@code false} for a read-only role
     */
    public boolean puedeEditar() {
        return puede(Permiso.GESTIONAR_CAMPEONATO);
    }

    /**
     * Finds the stored role by name, also accepting the former names ({@code ADMINISTRADOR}, {@code ADMIN} and
     * {@code VISITANTE}) that may come from data saved before the rename.
     *
     * @param texto stored role name
     * @return the role, or {@code null} if the name matches none
     */
    public static Rol desdeGuardado(String texto) {
        if (texto == null) {
            return null;
        }
        return switch (texto.trim().toUpperCase()) {
            case "ORGANIZADOR", "ADMINISTRADOR", "ADMIN" -> ORGANIZADOR;
            case "AFICIONADO", "VISITANTE" -> AFICIONADO;
            default -> null;
        };
    }
}
