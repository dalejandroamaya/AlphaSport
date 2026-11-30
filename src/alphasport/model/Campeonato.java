package alphasport.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * A championship with its {@link Equipo} list, {@link Partido} list, {@link Fase} list and
 * {@link ConfiguracionTorneo}. It hands out internal ids, records the champion and owner, and is what a backup or
 * history entry stores; the service layer drives it through its format.
 */
public class Campeonato implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Value of {@link #getIdCampeon()} while there is no champion. */
    public static final int SIN_CAMPEON = -1;

    private String nombreCampeonato;
    private TipoFormato formato;
    private ConfiguracionTorneo configuracion;
    private ArrayList<Equipo> equipos = new ArrayList<>();
    private ArrayList<Partido> partidos = new ArrayList<>();
    private ArrayList<Fase> fases = new ArrayList<>();
    private int siguienteIdEquipo = 1;
    private int siguienteIdPartido = 1;
    private int siguienteIdJugador = 1;
    private int pasoActual = 0;
    private int idCampeon = SIN_CAMPEON;
    private long semilla = System.currentTimeMillis();
    // Identifies the championship, both active and in the history.
    private String codigo;
    // Account id of the creating organizer (0 = no owner); older backups lack it.
    private int propietario;
    // When it was stored in the history.
    private String fechaArchivo;
    // Creation date YYYY-MM-DD (null in older files); no match may come before it.
    private String fechaCreacion;
    // Promotions and relegations this season started with (null in older files = none).
    private ArrayList<MovimientoDivision> movimientos = new ArrayList<>();

    public Campeonato() {
    }

    /**
     * Creates an empty championship.
     *
     * @param nombreCampeonato championship name
     * @param formato          championship format
     * @param configuracion    configurable rules
     */
    public Campeonato(String nombreCampeonato, TipoFormato formato, ConfiguracionTorneo configuracion) {
        this.nombreCampeonato = nombreCampeonato;
        this.formato = formato;
        this.configuracion = configuracion;
    }

    /**
     * Adds a team with a new id unless the name is already taken.
     *
     * @param nombre team name
     * @return the new team, or {@code null} if the name is in use
     */
    public Equipo agregarEquipo(String nombre) {
        if (buscarEquipoPorNombre(nombre) != null) {
            return null;
        }
        Equipo nuevo = new Equipo(siguienteIdEquipo++, nombre);
        equipos.add(nuevo);
        return nuevo;
    }

    /**
     * Finds a team by id.
     *
     * @param id team id
     * @return the team, or {@code null} if none has it
     */
    public Equipo buscarEquipo(int id) {
        for (Equipo e : equipos) {
            if (e.getId() == id) {
                return e;
            }
        }
        return null;
    }

    /**
     * Finds a team by name, ignoring case and surrounding spaces.
     *
     * @param nombre team name
     * @return the team, or {@code null} if none has it
     */
    public Equipo buscarEquipoPorNombre(String nombre) {
        for (Equipo e : equipos) {
            if (e.getNombreEquipo().equalsIgnoreCase(nombre.trim())) {
                return e;
            }
        }
        return null;
    }

    /**
     * Copies the active teams of another championship, with head coach and squad, to start a new one with the
     * same participants; names already present are skipped.
     *
     * @param origen teams to copy
     */
    public void importarEquipos(ArrayList<Equipo> origen) {
        for (Equipo viejo : origen) {
            if (viejo.isRetirado() || buscarEquipoPorNombre(viejo.getNombreEquipo()) != null) {
                continue;
            }
            Equipo nuevo = agregarEquipo(viejo.getNombreEquipo());
            nuevo.setEstadio(viejo.getEstadio());
            nuevo.setDivision(viejo.getDivision());
            nuevo.setEscudo(viejo.getEscudo());
            DirectorTecnico dt = viejo.getDirectorTecnico();
            if (dt != null) {
                nuevo.setDirectorTecnico(new DirectorTecnico(dt.getNombre(), dt.getDocumento(), dt.getNacionalidad()));
            }
            for (Jugador j : viejo.getJugadores()) {
                Jugador copia = new Jugador(j.getNombre(), j.getDocumento(), j.getDorsal(), j.getPosicion());
                copia.setId(nuevoIdJugador());
                copia.setFoto(j.getFoto());
                // It is the same person.
                copia.setCodigoPersona(j.getCodigoPersona());
                nuevo.agregarJugador(copia);
            }
        }
    }

    /**
     * Tells whether this is a league with more than one division.
     *
     * @return {@code true} for a league with divisions
     */
    public boolean tieneDivisiones() {
        return formato == TipoFormato.LIGA && configuracion.getDivisiones() > 1;
    }

    /**
     * Returns a team's division; teams left outside after removing divisions count in the last one.
     *
     * @param equipo the team
     * @return the division index
     */
    public int divisionDe(Equipo equipo) {
        return Math.min(equipo.getDivision(), configuracion.getDivisiones() - 1);
    }

    /**
     * Lists the active teams of a division in registration order.
     *
     * @param division division index
     * @return the teams
     */
    public ArrayList<Equipo> equiposDeDivision(int division) {
        ArrayList<Equipo> lista = new ArrayList<>();
        for (Equipo e : getEquiposActivos()) {
            if (divisionDe(e) == division) {
                lista.add(e);
            }
        }
        return lista;
    }

    /**
     * Returns the division with the fewest teams, where new teams go.
     *
     * @return the division index
     */
    public int divisionConMenosEquipos() {
        int mejor = 0;
        for (int d = 1; d < configuracion.getDivisiones(); d++) {
            if (equiposDeDivision(d).size() < equiposDeDivision(mejor).size()) {
                mejor = d;
            }
        }
        return mejor;
    }

    /**
     * Returns a unique id for a new player; ids never repeat across teams.
     *
     * @return the new player id
     */
    public int nuevoIdJugador() {
        // Files saved before this field existed.
        if (siguienteIdJugador <= 0) {
            siguienteIdJugador = 1;
        }
        for (Equipo e : equipos) {
            for (Jugador j : e.getJugadores()) {
                siguienteIdJugador = Math.max(siguienteIdJugador, j.getId() + 1);
            }
        }
        return siguienteIdJugador++;
    }

    /**
     * Finds a player of a team.
     *
     * @param idEquipo  team id
     * @param idJugador player id
     * @return the player, or {@code null} if not found
     */
    public Jugador buscarJugador(int idEquipo, int idJugador) {
        Equipo e = buscarEquipo(idEquipo);
        if (e != null) {
            for (Jugador j : e.getJugadores()) {
                if (j.getId() == idJugador) {
                    return j;
                }
            }
        }
        return null;
    }

    /**
     * Returns a team's name for display.
     *
     * @param idEquipo team id, or {@link Fase#LIBRE}
     * @return the name, {@code (libre)} for an empty slot, or {@code ?} if unknown
     */
    public String nombreDe(int idEquipo) {
        if (idEquipo == Fase.LIBRE) {
            return "(libre)";
        }
        Equipo e = buscarEquipo(idEquipo);
        return e == null ? "?" : e.getNombreEquipo();
    }

    /**
     * Lists the teams that have not withdrawn.
     *
     * @return the active teams
     */
    public ArrayList<Equipo> getEquiposActivos() {
        ArrayList<Equipo> activos = new ArrayList<>();
        for (Equipo e : equipos) {
            if (!e.isRetirado()) {
                activos.add(e);
            }
        }
        return activos;
    }

    /**
     * Creates and adds a match with a new id.
     *
     * @param idLocal     home team id
     * @param idVisitante away team id
     * @return the new match
     */
    public Partido crearPartido(int idLocal, int idVisitante) {
        Partido p = new Partido(siguienteIdPartido++, idLocal, idVisitante);
        partidos.add(p);
        return p;
    }

    /**
     * Finds a match by id.
     *
     * @param id match id
     * @return the match, or {@code null} if none has it
     */
    public Partido buscarPartido(int id) {
        for (Partido p : partidos) {
            if (p.getId() == id) {
                return p;
            }
        }
        return null;
    }

    /**
     * Lists the matches of a phase.
     *
     * @param indiceFase phase index
     * @return the matches
     */
    public ArrayList<Partido> partidosDeFase(int indiceFase) {
        ArrayList<Partido> lista = new ArrayList<>();
        for (Partido p : partidos) {
            if (p.getIndiceFase() == indiceFase) {
                lista.add(p);
            }
        }
        return lista;
    }

    /**
     * Returns the latest phase.
     *
     * @return the phase, or {@code null} before the championship starts
     */
    public Fase getFaseActual() {
        return fases.isEmpty() ? null : fases.get(fases.size() - 1);
    }

    /**
     * Tells whether the championship has started, meaning it has at least one phase.
     *
     * @return {@code true} once started
     */
    public boolean isIniciado() {
        return !fases.isEmpty();
    }

    /**
     * Tells whether the championship has a champion.
     *
     * @return {@code true} once finished
     */
    public boolean isTerminado() {
        return idCampeon != SIN_CAMPEON;
    }

    public String getNombreCampeonato() {
        return nombreCampeonato;
    }

    public void setNombreCampeonato(String nombreCampeonato) {
        this.nombreCampeonato = nombreCampeonato;
    }

    public TipoFormato getFormato() {
        return formato;
    }

    public void setFormato(TipoFormato formato) {
        this.formato = formato;
    }

    public ConfiguracionTorneo getConfiguracion() {
        return configuracion;
    }

    public void setConfiguracion(ConfiguracionTorneo configuracion) {
        this.configuracion = configuracion;
    }

    public ArrayList<Equipo> getEquipos() {
        return equipos;
    }

    public void setEquipos(ArrayList<Equipo> equipos) {
        this.equipos = equipos;
    }

    public ArrayList<Partido> getPartidos() {
        return partidos;
    }

    public void setPartidos(ArrayList<Partido> partidos) {
        this.partidos = partidos;
    }

    public ArrayList<Fase> getFases() {
        return fases;
    }

    public void setFases(ArrayList<Fase> fases) {
        this.fases = fases;
    }

    public int getPasoActual() {
        return pasoActual;
    }

    public void setPasoActual(int pasoActual) {
        this.pasoActual = pasoActual;
    }

    public int getIdCampeon() {
        return idCampeon;
    }

    public void setIdCampeon(int idCampeon) {
        this.idCampeon = idCampeon;
    }

    /**
     * Returns the championship code, creating a random 8-character one the first time.
     *
     * @return the code
     */
    public String getCodigo() {
        if (codigo == null) {
            codigo = java.util.UUID.randomUUID().toString().substring(0, 8);
        }
        return codigo;
    }

    public void setCodigo(String codigo) {
        this.codigo = codigo;
    }

    /**
     * Returns the account id of the organizer who created it ({@code torneos.propietario_id}).
     *
     * @return the owner id, or {@code 0} without owner
     */
    public int getPropietario() {
        return propietario;
    }

    public void setPropietario(int propietario) {
        this.propietario = propietario;
    }

    /**
     * Returns the previous season's promotions and relegations that placed each team in its division.
     *
     * @return an unmodifiable list, empty if there are none
     */
    public List<MovimientoDivision> getMovimientos() {
        return movimientos == null ? List.of() : java.util.Collections.unmodifiableList(movimientos);
    }

    public void setMovimientos(List<MovimientoDivision> movimientos) {
        this.movimientos = new ArrayList<>(movimientos);
    }

    public String getFechaArchivo() {
        return fechaArchivo;
    }

    public String getFechaCreacion() {
        return fechaCreacion;
    }

    public void setFechaCreacion(String fechaCreacion) {
        this.fechaCreacion = fechaCreacion;
    }

    public void setFechaArchivo(String fechaArchivo) {
        this.fechaArchivo = fechaArchivo;
    }

    /**
     * Tells whether at least one match has been played, which makes it worth keeping in the history.
     *
     * @return {@code true} if a match was played
     */
    public boolean tienePartidosJugados() {
        for (Partido p : partidos) {
            if (p.isJugado()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the next team id. The internal id counters are stored so an id of something deleted is never reused.
     *
     * @return the next team id
     */
    public int getSiguienteIdEquipo() {
        return siguienteIdEquipo;
    }

    public int getSiguienteIdPartido() {
        return siguienteIdPartido;
    }

    public int getSiguienteIdJugador() {
        return siguienteIdJugador;
    }

    /**
     * Restores the internal id counters read from storage.
     *
     * @param equipo  next team id
     * @param partido next match id
     * @param jugador next player id
     */
    public void restaurarContadores(int equipo, int partido, int jugador) {
        siguienteIdEquipo = equipo;
        siguienteIdPartido = partido;
        siguienteIdJugador = jugador;
    }

    public long getSemilla() {
        return semilla;
    }

    public void setSemilla(long semilla) {
        this.semilla = semilla;
    }
}
