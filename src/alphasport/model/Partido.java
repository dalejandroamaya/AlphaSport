package alphasport.model;

import java.io.Serializable;
import java.util.ArrayList;

/**
 * Match of a {@link Campeonato}: the phase, group, round and bracket it belongs to, its schedule, score and
 * penalties, and the {@link Gol}, {@link Tarjeta} and {@link Cambio} records, line-ups and formations. It also
 * holds the [REQ-07] public vote: its duration, early closing and the {@link VotoJugador} list.
 */
public class Partido implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Penalty score of a match without a shootout. */
    public static final int SIN_PENALES = -1;
    /** Hours the public vote lasts when the organizer picks no other duration. */
    public static final int HORAS_VOTACION_POR_DEFECTO = 6;

    private int id;
    // Championship step ("advance") that generated it.
    private int paso;
    // Index of the phase within the championship.
    private int indiceFase;
    // "A", "B"... only in group phases.
    private String grupo = "";
    // Match day (table phases) or round (knockout).
    private int ronda;
    private String nombreRonda = "";
    // Identifies the tie; both legs share it.
    private String serie = "";
    // 0 = single match, 1 = first leg, 2 = second leg.
    private int pierna;
    // Double elimination: Ganadores / Perdedores / Gran final.
    private String llave = "";
    // When true the match or tie needs a winner.
    private boolean eliminatorio;

    private int idLocal;
    private int idVisitante;

    private EstadoPartido estado = EstadoPartido.PENDIENTE;
    private int golesLocal;
    private int golesVisitante;
    private int penalesLocal = SIN_PENALES;
    private int penalesVisitante = SIN_PENALES;
    private int amarillasLocal;
    private int rojasLocal;
    private int amarillasVisitante;
    private int rojasVisitante;
    private ArrayList<Tarjeta> tarjetas = new ArrayList<>();
    private ArrayList<Cambio> cambios = new ArrayList<>();
    // Goals per player (null in older files).
    private ArrayList<Gol> goles = new ArrayList<>();
    // Ids of the starting eleven.
    private ArrayList<Integer> titularesLocal = new ArrayList<>();
    private ArrayList<Integer> titularesVisitante = new ArrayList<>();
    private String formacionLocal;
    private String formacionVisitante;

    private String fecha = "Por definir";
    private String hora = "";
    private String sede = "";
    private String observaciones = "";

   
    // Null in older files, where only the notes said so.
    private Boolean walkover = false;
    private long finalizadoEn;
    // 0 = default, as matches from older files arrive.
    private int horasVotacion;
    // Time the organizer closed the vote early; 0 = not closed.
    private long votacionCerradaEn;
    private ArrayList<VotoJugador> votos = new ArrayList<>();

    public Partido() {
    }

    /**
     * Creates a pending match.
     *
     * @param id          match id
     * @param idLocal     home team id
     * @param idVisitante away team id
     */
    public Partido(int id, int idLocal, int idVisitante) {
        this.id = id;
        this.idLocal = idLocal;
        this.idVisitante = idVisitante;
    }

    /**
     * Tells whether the match has been played.
     *
     * @return {@code true} in state {@link EstadoPartido#JUGADO}
     */
    public boolean isJugado() {
        return estado == EstadoPartido.JUGADO;
    }

    /**
     * Tells whether both penalty scores are recorded.
     *
     * @return {@code true} if there was a shootout
     */
    public boolean tienePenales() {
        return penalesLocal != SIN_PENALES && penalesVisitante != SIN_PENALES;
    }

    /**
     * Tells whether a team plays this match.
     *
     * @param idEquipo team id
     * @return {@code true} if it is home or away
     */
    public boolean involucra(int idEquipo) {
        return idLocal == idEquipo || idVisitante == idEquipo;
    }

    /**
     * Returns the rival of a team in this match.
     *
     * @param idEquipo team id
     * @return the other team's id
     */
    public int getRival(int idEquipo) {
        return idLocal == idEquipo ? idVisitante : idLocal;
    }

    /**
     * Returns the goals a team scored in this match.
     *
     * @param idEquipo team id
     * @return the team's goals
     */
    public int getGolesDe(int idEquipo) {
        return idLocal == idEquipo ? golesLocal : golesVisitante;
    }

    /**
     * Returns the winner of this match, counting penalties.
     *
     * @return the winning team id, or {@code -1} if unplayed or drawn without penalties
     */
    public int getGanador() {
        if (!isJugado()) {
            return -1;
        }
        if (golesLocal > golesVisitante) {
            return idLocal;
        }
        if (golesVisitante > golesLocal) {
            return idVisitante;
        }
        if (tienePenales() && penalesLocal != penalesVisitante) {
            return penalesLocal > penalesVisitante ? idLocal : idVisitante;
        }
        return -1;
    }

    /**
     * Resets the match to unplayed, for example to fix a mistake, clearing the result, records and votes.
     */
    public void reiniciarResultado() {
        estado = EstadoPartido.PENDIENTE;
        golesLocal = 0;
        golesVisitante = 0;
        penalesLocal = SIN_PENALES;
        penalesVisitante = SIN_PENALES;
        amarillasLocal = 0;
        rojasLocal = 0;
        amarillasVisitante = 0;
        rojasVisitante = 0;
        getTarjetas().clear();
        getCambios().clear();
        getGoles().clear();
        // The starting eleven, formation and vote hours are kept: they are decided before kick-off.
        walkover = false;
        finalizadoEn = 0;
        votacionCerradaEn = 0;
        getVotos().clear();
    }

    /**
     * Copies the result, records, schedule and votes of another match; editing works on such a copy.
     *
     * @param otro match to copy from
     */
    public void copiarDatosDe(Partido otro) {
        estado = otro.estado;
        golesLocal = otro.golesLocal;
        golesVisitante = otro.golesVisitante;
        penalesLocal = otro.penalesLocal;
        penalesVisitante = otro.penalesVisitante;
        amarillasLocal = otro.amarillasLocal;
        rojasLocal = otro.rojasLocal;
        amarillasVisitante = otro.amarillasVisitante;
        rojasVisitante = otro.rojasVisitante;
        tarjetas = new ArrayList<>();
        for (Tarjeta t : otro.getTarjetas()) {
            tarjetas.add(t.copia());
        }
        cambios = new ArrayList<>();
        for (Cambio c : otro.getCambios()) {
            cambios.add(c.copia());
        }
        goles = new ArrayList<>();
        for (Gol g : otro.getGoles()) {
            goles.add(g.copia());
        }
        titularesLocal = new ArrayList<>(otro.getTitularesLocal());
        titularesVisitante = new ArrayList<>(otro.getTitularesVisitante());
        formacionLocal = otro.formacionLocal;
        formacionVisitante = otro.formacionVisitante;
        fecha = otro.fecha;
        hora = otro.hora;
        sede = otro.sede;
        observaciones = otro.observaciones;
        walkover = otro.isWalkover();
        finalizadoEn = otro.finalizadoEn;
        horasVotacion = otro.horasVotacion;
        votacionCerradaEn = otro.votacionCerradaEn;
        votos = new ArrayList<>();
        for (VotoJugador v : otro.getVotos()) {
            votos.add(v.copia());
        }
    }

    /**
     * Tells whether the match was won by walkover; it was not played, so it has no ratings or vote.
     *
     * @return {@code true} for a walkover
     */
    public boolean isWalkover() {
        // Files saved before this field existed.
        if (walkover == null) {
            walkover = isJugado() && observaciones != null
                    && (observaciones.startsWith("W.O. a favor de ") || observaciones.startsWith("W.O. por retiro de "));
        }
        return walkover;
    }

    public void setWalkover(boolean walkover) {
        this.walkover = walkover;
    }

    /**
     * Tells whether the result is still a walkover's: 3-0 with nothing recorded from a played match.
     *
     * @return {@code true} if it looks like a walkover result
     */
    public boolean tieneResultadoDeWalkover() {
        return isJugado() && Math.max(golesLocal, golesVisitante) == 3 && Math.min(golesLocal, golesVisitante) == 0
                && getGoles().isEmpty() && getTarjetas().isEmpty() && getCambios().isEmpty();
    }

    /**
     * Returns the score for display, with penalties when there were any.
     *
     * @return the score, or {@code vs} if unplayed
     */
    public String getMarcador() {
        if (!isJugado()) {
            return "vs";
        }
        String texto = golesLocal + " - " + golesVisitante;
        if (tienePenales()) {
            texto += " (" + penalesLocal + "-" + penalesVisitante + " pen)";
        }
        return texto;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getPaso() {
        return paso;
    }

    public void setPaso(int paso) {
        this.paso = paso;
    }

    public int getIndiceFase() {
        return indiceFase;
    }

    public void setIndiceFase(int indiceFase) {
        this.indiceFase = indiceFase;
    }

    public String getGrupo() {
        return grupo;
    }

    public void setGrupo(String grupo) {
        this.grupo = grupo;
    }

    public int getRonda() {
        return ronda;
    }

    public void setRonda(int ronda) {
        this.ronda = ronda;
    }

    public String getNombreRonda() {
        return nombreRonda;
    }

    public void setNombreRonda(String nombreRonda) {
        this.nombreRonda = nombreRonda;
    }

    public String getSerie() {
        return serie;
    }

    public void setSerie(String serie) {
        this.serie = serie;
    }

    public int getPierna() {
        return pierna;
    }

    public void setPierna(int pierna) {
        this.pierna = pierna;
    }

    public String getLlave() {
        return llave;
    }

    public void setLlave(String llave) {
        this.llave = llave;
    }

    public boolean isEliminatorio() {
        return eliminatorio;
    }

    public void setEliminatorio(boolean eliminatorio) {
        this.eliminatorio = eliminatorio;
    }

    public int getIdLocal() {
        return idLocal;
    }

    public void setIdLocal(int idLocal) {
        this.idLocal = idLocal;
    }

    public int getIdVisitante() {
        return idVisitante;
    }

    public void setIdVisitante(int idVisitante) {
        this.idVisitante = idVisitante;
    }

    public EstadoPartido getEstado() {
        return estado;
    }

    public void setEstado(EstadoPartido estado) {
        this.estado = estado;
    }

    public int getGolesLocal() {
        return golesLocal;
    }

    public void setGolesLocal(int golesLocal) {
        this.golesLocal = golesLocal;
    }

    public int getGolesVisitante() {
        return golesVisitante;
    }

    public void setGolesVisitante(int golesVisitante) {
        this.golesVisitante = golesVisitante;
    }

    public int getPenalesLocal() {
        return penalesLocal;
    }

    public void setPenalesLocal(int penalesLocal) {
        this.penalesLocal = penalesLocal;
    }

    public int getPenalesVisitante() {
        return penalesVisitante;
    }

    public void setPenalesVisitante(int penalesVisitante) {
        this.penalesVisitante = penalesVisitante;
    }

    public int getAmarillasLocal() {
        return amarillasLocal;
    }

    public void setAmarillasLocal(int amarillasLocal) {
        this.amarillasLocal = amarillasLocal;
    }

    public int getRojasLocal() {
        return rojasLocal;
    }

    public void setRojasLocal(int rojasLocal) {
        this.rojasLocal = rojasLocal;
    }

    public int getAmarillasVisitante() {
        return amarillasVisitante;
    }

    public void setAmarillasVisitante(int amarillasVisitante) {
        this.amarillasVisitante = amarillasVisitante;
    }

    public int getRojasVisitante() {
        return rojasVisitante;
    }

    public void setRojasVisitante(int rojasVisitante) {
        this.rojasVisitante = rojasVisitante;
    }

    public ArrayList<Tarjeta> getTarjetas() {
        // Files saved before per-player cards existed.
        if (tarjetas == null) {
            tarjetas = new ArrayList<>();
        }
        return tarjetas;
    }

    public ArrayList<Cambio> getCambios() {
        // Files saved before substitutions existed.
        if (cambios == null) {
            cambios = new ArrayList<>();
        }
        return cambios;
    }

    public void setCambios(ArrayList<Cambio> cambios) {
        this.cambios = cambios;
    }

   
    public ArrayList<Gol> getGoles() {
        if (goles == null) { 
            goles = new ArrayList<>();
        }
        return goles;
    }

    public void setGoles(ArrayList<Gol> goles) {
        this.goles = goles;
    }

    public ArrayList<Integer> getTitularesLocal() {
        // Files saved before the starting eleven existed.
        if (titularesLocal == null) {
            titularesLocal = new ArrayList<>();
        }
        return titularesLocal;
    }

    public ArrayList<Integer> getTitularesVisitante() {
        if (titularesVisitante == null) {
            titularesVisitante = new ArrayList<>();
        }
        return titularesVisitante;
    }

    /**
     * Returns the starting eleven of a team in this match.
     *
     * @param idEquipo team id
     * @return the player ids
     */
    public ArrayList<Integer> getTitularesDe(int idEquipo) {
        return idEquipo == idLocal ? getTitularesLocal() : getTitularesVisitante();
    }

    /**
     * Sets both starting elevens.
     *
     * @param local     home player ids
     * @param visitante away player ids
     */
    public void setTitulares(ArrayList<Integer> local, ArrayList<Integer> visitante) {
        this.titularesLocal = local;
        this.titularesVisitante = visitante;
    }

    /**
     * Tells whether the match is being played.
     *
     * @return {@code true} in state {@link EstadoPartido#EN_JUEGO}
     */
    public boolean isEnJuego() {
        return estado == EstadoPartido.EN_JUEGO;
    }

    /**
     * Stores the per-player cards and updates the per-team totals used by the fair-play tiebreaker. The home team
     * id is passed because this object may only be a copy of the data.
     *
     * @param tarjetas      cards of the match
     * @param idEquipoLocal home team id
     */
    public void setTarjetas(ArrayList<Tarjeta> tarjetas, int idEquipoLocal) {
        this.tarjetas = tarjetas;
        amarillasLocal = 0;
        rojasLocal = 0;
        amarillasVisitante = 0;
        rojasVisitante = 0;
        for (Tarjeta t : tarjetas) {
            boolean local = t.getIdEquipo() == idEquipoLocal;
            if (t.isRoja()) {
                if (local) {
                    rojasLocal++;
                } else {
                    rojasVisitante++;
                }
            } else if (local) {
                amarillasLocal++;
            } else {
                amarillasVisitante++;
            }
        }
    }

    public String getFecha() {
        return fecha;
    }

    public void setFecha(String fecha) {
        this.fecha = fecha;
    }

    public String getHora() {
        return hora;
    }

    public void setHora(String hora) {
        this.hora = hora;
    }

    public String getSede() {
        return sede;
    }

    public void setSede(String sede) {
        this.sede = sede;
    }

    public String getObservaciones() {
        return observaciones;
    }

    public void setObservaciones(String observaciones) {
        this.observaciones = observaciones;
    }

    
    public long getFinalizadoEn() {
        return finalizadoEn;
    }

    public void setFinalizadoEn(long finalizadoEn) {
        this.finalizadoEn = finalizadoEn;
    }

    /**
     * Returns how many hours the public vote lasts after the match ends.
     *
     * @return the hours, or {@link #HORAS_VOTACION_POR_DEFECTO} when unset
     */
    public int getHorasVotacion() {
        return horasVotacion > 0 ? horasVotacion : HORAS_VOTACION_POR_DEFECTO;
    }

    public void setHorasVotacion(int horasVotacion) {
        this.horasVotacion = horasVotacion;
    }

    /**
     * Returns when the organizer closed the vote early.
     *
     * @return the time in ms, or {@code 0} if not closed early
     */
    public long getVotacionCerradaEn() {
        return votacionCerradaEn;
    }

    public void setVotacionCerradaEn(long votacionCerradaEn) {
        this.votacionCerradaEn = votacionCerradaEn;
    }

    
    public ArrayList<VotoJugador> getVotos() {
        if (votos == null) { 
            votos = new ArrayList<>();
        }
        return votos;
    }

    @Override
    public String toString() {
        return "Partido{" + "id=" + id + ", local=" + idLocal + ", visitante=" + idVisitante
                + ", marcador=" + getMarcador() + ", estado=" + estado + '}';
    }

    /**
     * Returns the home formation.
     *
     * @return the formation text, or {@code ""} if the coach has not chosen one
     */
    public String getFormacionLocal() {
        return formacionLocal == null ? "" : formacionLocal;
    }

    /**
     * Returns the away formation.
     *
     * @return the formation text, or {@code ""} if the coach has not chosen one
     */
    public String getFormacionVisitante() {
        return formacionVisitante == null ? "" : formacionVisitante;
    }

    /**
     * Returns the formation of a team in this match.
     *
     * @param idEquipo team id
     * @return the formation text, or {@code ""} if not chosen
     */
    public String getFormacionDe(int idEquipo) {
        return idEquipo == idLocal ? getFormacionLocal() : getFormacionVisitante();
    }

    /**
     * Sets both formations, checked with {@link Formacion#desdeTexto}; {@code ""} or {@code null} leaves one unset.
     *
     * @param local     home formation
     * @param visitante away formation
     * @throws IllegalArgumentException if a formation is unknown
     */
    public void setFormaciones(String local, String visitante) {
        this.formacionLocal = normalizarFormacion(local);
        this.formacionVisitante = normalizarFormacion(visitante);
    }

    private static String normalizarFormacion(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        Formacion f = Formacion.desdeTexto(texto);
        if (f == null) {
            throw new IllegalArgumentException("Formación desconocida: " + texto);
        }
        return f.getTexto();
    }
}