package alphasport.model;

import java.io.Serializable;
import java.util.ArrayList;

/**
 * Team of a {@link Campeonato} with its {@link Jugador} squad and {@link DirectorTecnico}. It stores no points or
 * goals: those are computed from the matches by {@code alphasport.service.TablaPosiciones}, so the table stays
 * right when a match is edited or deleted.
 */
public class Equipo implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private String nombreEquipo;
    private String estadio;
    private boolean retirado;
    private DirectorTecnico directorTecnico;
    private ArrayList<Jugador> jugadores = new ArrayList<>();
    // Division in a league with divisions: 0 = Liga A, 1 = Liga B... (0 in older files).
    private int division;
    // Crest image name; null or "" draws a crest with the initials.
    private String escudo;

    public Equipo() {
    }

    /**
     * Returns the crest image name.
     *
     * @return the name, or {@code ""} when the crest is drawn with the initials
     */
    public String getEscudo() {
        return escudo == null ? "" : escudo;
    }

    public void setEscudo(String escudo) {
        this.escudo = escudo == null ? "" : escudo;
    }

    public int getDivision() {
        return division;
    }

    public void setDivision(int division) {
        this.division = Math.max(0, division);
    }

    /**
     * Creates a team without stadium.
     *
     * @param id           team id
     * @param nombreEquipo team name
     */
    public Equipo(int id, String nombreEquipo) {
        this.id = id;
        this.nombreEquipo = nombreEquipo;
        this.estadio = "";
    }

    /**
     * Adds a player unless the shirt number is already taken.
     *
     * @param jugador player to add
     * @return {@code true} if added, {@code false} if the number is in use
     */
    public boolean agregarJugador(Jugador jugador) {
        if (buscarJugadorPorDorsal(jugador.getDorsal()) != null) {
            return false;
        }
        jugadores.add(jugador);
        return true;
    }

    /**
     * Removes the player with the given shirt number.
     *
     * @param dorsal shirt number
     * @return {@code true} if a player was removed
     */
    public boolean eliminarJugador(int dorsal) {
        Jugador j = buscarJugadorPorDorsal(dorsal);
        if (j == null) {
            return false;
        }
        jugadores.remove(j);
        return true;
    }

    /**
     * Finds a player by shirt number.
     *
     * @param dorsal shirt number
     * @return the player, or {@code null} if none has it
     */
    public Jugador buscarJugadorPorDorsal(int dorsal) {
        for (Jugador j : jugadores) {
            if (j.getDorsal() == dorsal) {
                return j;
            }
        }
        return null;
    }

    /**
     * Returns the head coach's name.
     *
     * @return the name, or {@code Sin asignar} when there is none
     */
    public String getNombreDirectorTecnico() {
        if (directorTecnico == null || directorTecnico.getNombre() == null) {
            return "Sin asignar";
        }
        return directorTecnico.getNombre();
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getNombreEquipo() {
        return nombreEquipo;
    }

    public void setNombreEquipo(String nombreEquipo) {
        this.nombreEquipo = nombreEquipo;
    }

    public String getEstadio() {
        return estadio;
    }

    public void setEstadio(String estadio) {
        this.estadio = estadio;
    }

    public boolean isRetirado() {
        return retirado;
    }

    public void setRetirado(boolean retirado) {
        this.retirado = retirado;
    }

    public DirectorTecnico getDirectorTecnico() {
        return directorTecnico;
    }

    public void setDirectorTecnico(DirectorTecnico directorTecnico) {
        this.directorTecnico = directorTecnico;
    }

    public ArrayList<Jugador> getJugadores() {
        return jugadores;
    }

    public void setJugadores(ArrayList<Jugador> jugadores) {
        this.jugadores = jugadores;
    }

    @Override
    public String toString() {
        return nombreEquipo;
    }
}
