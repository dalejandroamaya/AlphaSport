package alphasport.service;

import alphasport.model.DirectorTecnico;
import alphasport.model.Equipo;
import alphasport.model.Jugador;
import alphasport.persistence.PersistenciaException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Teams and squads of the active championship in {@link ContextoCampeonato}: creating, editing and removing them,
 * their photos and crests, each team's division and the test data from {@link DatosPrueba}. Squads are validated
 * with {@link ReglasPlantilla}.
 */
public class EquiposService {

    private final ContextoCampeonato ctx;

    /**
     * Creates the service on the shared championship context.
     *
     * @param ctx context of the active championship
     */
    public EquiposService(ContextoCampeonato ctx) {
        this.ctx = ctx;
    }

    /**
     * Adds a team without squad to the division with the fewest teams.
     *
     * @param nombre team name
     * @throws ReglaNegocioException if there is no championship, it already started, the name is blank or exists
     * @throws PersistenciaException if the storage rejects the change
     */
    public void agregarEquipo(String nombre) throws PersistenciaException {
        ctx.exigirCampeonato();
        ctx.exigirNoIniciado();
        if (nombre == null || nombre.isBlank()) {
            throw new ReglaNegocioException("Escriba el nombre del equipo.");
        }
        int division = ctx.campeonato().divisionConMenosEquipos();
        Equipo nuevo = ctx.campeonato().agregarEquipo(nombre.trim());
        if (nuevo == null) {
            throw new ReglaNegocioException("El equipo «" + nombre.trim() + "» ya existe.");
        }
        nuevo.setDivision(division);
        ctx.guardar();
    }

    /**
     * Moves a team to another division before the league starts.
     *
     * @param idEquipo team identifier
     * @param division division index, Liga A being {@code 0}
     * @throws ReglaNegocioException if it is not a league that has not started, the team or the division does not exist
     * @throws PersistenciaException if the storage rejects the change
     */
    public void cambiarDivision(int idEquipo, int division) throws PersistenciaException {
        ctx.exigirLigaSinIniciar();
        Equipo equipo = ctx.buscarEquipo(idEquipo);
        if (division < 0 || division >= ctx.campeonato().getConfiguracion().getDivisiones()) {
            throw new ReglaNegocioException("Esa división no existe.");
        }
        equipo.setDivision(division);
        ctx.guardar();
    }

    /**
     * Creates or edits a team keeping its current crest.
     *
     * @param idEquipo  team identifier, or {@code null} for a new team
     * @param nombre    team name
     * @param estadio   stadium name
     * @param dt        coach, or {@code null}
     * @param jugadores full squad
     * @throws ReglaNegocioException if any team or squad rule fails
     * @throws PersistenciaException if the storage rejects the change
     */
    public void guardarEquipo(Integer idEquipo, String nombre, String estadio, DirectorTecnico dt, List<Jugador> jugadores)
            throws PersistenciaException {
        guardarEquipo(idEquipo, nombre, estadio, dt, jugadores, null);
    }

    /**
     * Creates or edits a team. Each player photo and the crest may be a new photo as a data URL (normalized and
     * stored), the name of the current one, or {@code ""} for none.
     *
     * @param idEquipo  team identifier, or {@code null} for a new team
     * @param nombre    team name
     * @param estadio   stadium name
     * @param dt        coach, or {@code null}
     * @param jugadores full squad
     * @param escudo    crest, or {@code null} to keep the current one
     * @throws ReglaNegocioException if there is no championship, the name is blank or taken, a shirt number or
     *                               document is invalid or repeated, or a new team is added after the start
     * @throws PersistenciaException if the storage rejects the change
     */
    public void guardarEquipo(Integer idEquipo, String nombre, String estadio, DirectorTecnico dt, List<Jugador> jugadores,
            String escudo) throws PersistenciaException {
        ctx.exigirCampeonato();
        String limpio = nombre == null ? "" : nombre.trim();
        if (limpio.isEmpty()) {
            throw new ReglaNegocioException("Debe ingresar un nombre.");
        }
        Equipo existente = idEquipo == null ? null : ctx.buscarEquipo(idEquipo);
        Equipo homonimo = ctx.campeonato().buscarEquipoPorNombre(limpio);
        if (homonimo != null && homonimo != existente) {
            throw new ReglaNegocioException("El equipo " + limpio + " ya existe.");
        }
        validarDorsales(jugadores);
        ReglasPlantilla.validarFormatoDocumentos(dt, jugadores);
        jugadores.forEach(j -> j.setDocumento(ReglasPlantilla.soloDigitos(j.getDocumento())));
        if (dt != null) {
            dt.setDocumento(ReglasPlantilla.soloDigitos(dt.getDocumento()));
        }
        ReglasPlantilla.validarDocumentos(ctx.campeonato(), existente, jugadores);
        Equipo equipo = existente;
        if (equipo == null) {
            ctx.exigirNoIniciado();
            equipo = ctx.campeonato().agregarEquipo(limpio);
        }
        equipo.setNombreEquipo(limpio);
        equipo.setEstadio(estadio == null ? "" : estadio.trim());
        equipo.setDirectorTecnico(dt);
        for (Jugador j : jugadores) {
            if (j.getId() == 0) {
                j.setId(ctx.campeonato().nuevoIdJugador());
            } else if (existente != null && ctx.campeonato().buscarJugador(existente.getId(), j.getId()) != null) {
                // The screen rebuilds the player object; it is still the same person.
                j.setCodigoPersona(ctx.campeonato().buscarJugador(existente.getId(), j.getId()).getCodigoPersona());
            }
            j.setFoto(ctx.fotos().resolver(j.getFoto(), false));
        }
        if (escudo != null) {
            equipo.setEscudo(ctx.fotos().resolver(escudo, true));
        }
        equipo.setJugadores(new ArrayList<>(jugadores));
        ctx.guardar();
    }

    /**
     * Changes or removes the ID-style photo of a player.
     *
     * @param idEquipo  team identifier
     * @param idJugador player identifier
     * @param dataUrl   new photo as a data URL, or blank to remove it
     * @return the message for the user
     * @throws ReglaNegocioException if there is no championship, the player is not in the squad or the photo is invalid
     * @throws PersistenciaException if the storage rejects the change
     */
    public String cambiarFotoJugador(int idEquipo, int idJugador, String dataUrl) throws PersistenciaException {
        ctx.exigirCampeonato();
        Jugador j = ctx.campeonato().buscarJugador(idEquipo, idJugador);
        if (j == null) {
            throw new ReglaNegocioException("Ese jugador ya no está en la plantilla.");
        }
        boolean quitar = dataUrl == null || dataUrl.isBlank();
        j.setFoto(quitar ? "" : ctx.fotos().guardarJugador(dataUrl));
        ctx.guardar();
        return quitar ? "Foto de " + j.getNombre() + " eliminada." : "Foto de " + j.getNombre() + " actualizada.";
    }

    /**
     * Changes or removes the crest of a team.
     *
     * @param idEquipo team identifier
     * @param dataUrl  new crest as a data URL, or blank to remove it
     * @return the message for the user
     * @throws ReglaNegocioException if there is no championship, the team does not exist or the image is invalid
     * @throws PersistenciaException if the storage rejects the change
     */
    public String cambiarEscudo(int idEquipo, String dataUrl) throws PersistenciaException {
        ctx.exigirCampeonato();
        Equipo e = ctx.buscarEquipo(idEquipo);
        boolean quitar = dataUrl == null || dataUrl.isBlank();
        e.setEscudo(quitar ? "" : ctx.fotos().guardarEscudo(dataUrl));
        ctx.guardar();
        return quitar ? "Escudo de " + e.getNombreEquipo() + " eliminado." : "Escudo de " + e.getNombreEquipo() + " actualizado.";
    }

    /**
     * Loads test teams with a full squad generated from a seed; the same seed always gives the same data. It can
     * also fill the squads of existing teams that have no players.
     *
     * @param semilla             seed
     * @param cantidad            number of new teams, up to {@link DatosPrueba#MAXIMO_EQUIPOS}
     * @param completarExistentes whether to fill empty squads
     * @return the message for the user
     * @throws ReglaNegocioException if there is no championship, new teams are requested after the start, or
     *                               there is nothing to create
     * @throws PersistenciaException if the storage rejects the change
     */
    public String cargarDatosPrueba(int semilla, int cantidad, boolean completarExistentes) throws PersistenciaException {
        ctx.exigirCampeonato();
        int pedidos = Math.max(0, Math.min(DatosPrueba.MAXIMO_EQUIPOS, cantidad));
        if (pedidos > 0) {
            ctx.exigirNoIniciado();
        }
        List<Equipo> sinPlantilla = new ArrayList<>();
        List<String> usados = new ArrayList<>();
        for (Equipo e : ctx.campeonato().getEquipos()) {
            usados.add(e.getNombreEquipo());
            if (completarExistentes && !e.isRetirado() && e.getJugadores().isEmpty()) {
                sinPlantilla.add(e);
            }
        }
        if (pedidos == 0 && sinPlantilla.isEmpty()) {
            throw new ReglaNegocioException(completarExistentes ? "Todos los equipos ya tienen plantilla. Indique cuántos equipos nuevos crear."
                    : "Indique cuántos equipos de prueba crear.");
        }
        DatosPrueba.Resultado r = DatosPrueba.generar(semilla, pedidos, usados, sinPlantilla.size());
        // The same seed repeats documents, so those already in the championship are replaced by free ones.
        Set<String> documentos = ReglasPlantilla.documentosEnUso(ctx.campeonato());
        r.equipos().forEach(e -> documentosLibres(e.jugadores(), documentos));
        r.plantillas().forEach(p -> documentosLibres(p, documentos));
        for (DatosPrueba.EquipoPrueba e : r.equipos()) {
            // Spreads the teams across the divisions.
            int division = ctx.campeonato().divisionConMenosEquipos();
            Equipo equipo = ctx.campeonato().agregarEquipo(e.nombre());
            equipo.setDivision(division);
            equipo.setEstadio(e.estadio());
            equipo.setDirectorTecnico(e.dt());
            asignarIds(e.jugadores());
            equipo.setJugadores(e.jugadores());
        }
        for (int i = 0; i < sinPlantilla.size(); i++) {
            ArrayList<Jugador> jugadores = r.plantillas().get(i);
            asignarIds(jugadores);
            sinPlantilla.get(i).setJugadores(jugadores);
        }
        ctx.guardar();
        int creados = r.equipos().size();
        String texto = creados == 0 ? "" : creados + (creados == 1 ? " equipo de prueba creado" : " equipos de prueba creados");
        if (!sinPlantilla.isEmpty()) {
            texto += (texto.isEmpty() ? "Plantilla completada en " : "; plantilla completada en ") + sinPlantilla.size()
                    + (sinPlantilla.size() == 1 ? " equipo" : " equipos");
        }
        if (creados < pedidos) {
            texto += " (no hay más nombres de prueba libres)";
        }
        return texto + ". Semilla " + semilla + ".";
    }

    /** Replaces documents already in use with the next free number and records them as used. */
    private static void documentosLibres(List<Jugador> jugadores, Set<String> usados) {
        for (Jugador j : jugadores) {
            String documento = j.getDocumento();
            while (!usados.add(ReglasPlantilla.claveDocumento(documento))) {
                documento = documento.matches("\\d{1,17}") ? String.valueOf(Long.parseLong(documento) + 1) : documento + "1";
            }
            j.setDocumento(documento);
        }
    }

    private void asignarIds(List<Jugador> jugadores) {
        for (Jugador j : jugadores) {
            j.setId(ctx.campeonato().nuevoIdJugador());
        }
    }

    /**
     * Withdraws a team; the engine decides how its matches are resolved.
     *
     * @param idEquipo team identifier
     * @return the message for the user
     * @throws ReglaNegocioException if there is no championship or the team does not exist
     * @throws PersistenciaException if the storage rejects the change
     */
    public String quitarEquipo(int idEquipo) throws PersistenciaException {
        ctx.exigirCampeonato();
        String mensaje = ctx.motor().retirarEquipo(ctx.buscarEquipo(idEquipo));
        ctx.guardar();
        return mensaje;
    }

    private void validarDorsales(List<Jugador> jugadores) {
        Set<Integer> usados = new HashSet<>();
        for (Jugador j : jugadores) {
            if (j.getNombre() == null || j.getNombre().isBlank()) {
                throw new ReglaNegocioException("Escriba el nombre del jugador.");
            }
            if (j.getDorsal() < 1 || j.getDorsal() > 99) {
                throw new ReglaNegocioException("El dorsal debe estar entre 1 y 99.");
            }
            if (!usados.add(j.getDorsal())) {
                throw new ReglaNegocioException("El dorsal " + j.getDorsal() + " ya está en uso.");
            }
        }
    }
}
