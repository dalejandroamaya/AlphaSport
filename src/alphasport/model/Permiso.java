package alphasport.model;

/**
 * What a role may do. A new role (for example, the player of a Fantasy mode) is just another set of permissions
 * in {@link Rol}: the screens and the server ask for the permission, never for the role.
 */
public enum Permiso {
    /** View the championship, statistics, history and published news. */
    VER("ver el campeonato"),
    /** Create, edit and delete the championship, teams, matches, votes and history. */
    GESTIONAR_CAMPEONATO("crear, editar ni eliminar"),
    /** Publish, approve and delete news and comments, and see pending proposals. */
    MODERAR_NOTICIAS("publicar ni moderar noticias"),
    /** Propose a news item, which stays pending until approved. */
    PROPONER_NOTICIA("proponer noticias"),
    /** Comment on published news. */
    COMENTAR("comentar"),
    /** Rate the players of a match. The organizer does not vote, since it already shapes the match record. */
    VOTAR_JUGADORES("calificar a los jugadores");

    private final String accion;

    Permiso(String accion) {
        this.accion = accion;
    }

    /**
     * Returns what the permission allows, worded for the «no puede ...» message.
     *
     * @return the action text
     */
    public String getAccion() {
        return accion;
    }
}
