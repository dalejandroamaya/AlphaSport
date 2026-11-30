package alphasport.service;

import java.util.ArrayList;
import alphasport.model.Campeonato;
import alphasport.model.Partido;
import alphasport.model.Tarjeta;

/**
 * Tracks the cards of each player and the resulting suspensions of a {@link Campeonato}. A red card with N
 * matchdays keeps the player out of the next N matches of the team in fixture order; a matchday counts as served
 * once that match is played, so postponed matches do not count until they are played.
 */
public class Sanciones {

    /** A card with the match where it was shown and, for a red card, the matchdays still to serve. */
    public static class Registro {

        private final Partido partido;
        private final Tarjeta tarjeta;
        private final int fechasPendientes;

        Registro(Partido partido, Tarjeta tarjeta, int fechasPendientes) {
            this.partido = partido;
            this.tarjeta = tarjeta;
            this.fechasPendientes = fechasPendientes;
        }

        public Partido getPartido() {
            return partido;
        }

        public Tarjeta getTarjeta() {
            return tarjeta;
        }

        public int getFechasPendientes() {
            return fechasPendientes;
        }
    }

    private final Campeonato campeonato;

    /**
     * Creates the tracker for a championship.
     *
     * @param campeonato championship whose cards are tracked
     */
    public Sanciones(Campeonato campeonato) {
        this.campeonato = campeonato;
    }

    /**
     * Lists every card of the played matches, in fixture order.
     *
     * @return the cards with their match and pending matchdays
     */
    public ArrayList<Registro> listar() {
        ArrayList<Registro> lista = new ArrayList<>();
        for (Partido p : campeonato.getPartidos()) {
            if (!p.isJugado()) {
                continue;
            }
            for (Tarjeta t : p.getTarjetas()) {
                lista.add(new Registro(p, t, t.isRoja() ? fechasPendientes(p, t) : 0));
            }
        }
        return lista;
    }

    private ArrayList<Partido> partidosSiguientes(Partido desde, int idEquipo) {
        ArrayList<Partido> siguientes = new ArrayList<>();
        for (Partido p : campeonato.getPartidos()) {
            if (p.getId() > desde.getId() && p.involucra(idEquipo)) {
                siguientes.add(p);
            }
        }
        siguientes.sort((a, b) -> Integer.compare(a.getId(), b.getId()));
        return siguientes;
    }

    /**
     * Counts the matchdays a red card still has to be served.
     *
     * @param partidoRoja match where the card was shown
     * @param roja        red card
     * @return the matchdays left
     */
    public int fechasPendientes(Partido partidoRoja, Tarjeta roja) {
        ArrayList<Partido> siguientes = partidosSiguientes(partidoRoja, roja.getIdEquipo());
        int cumplidas = 0;
        for (int i = 0; i < siguientes.size() && i < roja.getFechasSuspension(); i++) {
            if (siguientes.get(i).isJugado()) {
                cumplidas++;
            }
        }
        return roja.getFechasSuspension() - cumplidas;
    }

    /**
     * Lists the red cards from earlier matches that keep a player out of this match.
     *
     * @param objetivo match to check
     * @return the red cards that apply
     */
    public ArrayList<Tarjeta> suspendidosEn(Partido objetivo) {
        ArrayList<Tarjeta> suspendidos = new ArrayList<>();
        for (Partido p : campeonato.getPartidos()) {
            if (!p.isJugado() || p.getId() >= objetivo.getId()) {
                continue;
            }
            for (Tarjeta t : p.getTarjetas()) {
                if (t.isRoja() && objetivo.involucra(t.getIdEquipo())) {
                    ArrayList<Partido> siguientes = partidosSiguientes(p, t.getIdEquipo());
                    for (int i = 0; i < siguientes.size() && i < t.getFechasSuspension(); i++) {
                        if (siguientes.get(i).getId() == objetivo.getId()) {
                            suspendidos.add(t);
                        }
                    }
                }
            }
        }
        return suspendidos;
    }

    /**
     * Tells whether a player is suspended for a match.
     *
     * @param partido   match to check
     * @param idJugador player identifier
     * @return {@code true} if a red card keeps the player out
     */
    public boolean estaSuspendido(Partido partido, int idJugador) {
        for (Tarjeta t : suspendidosEn(partido)) {
            if (t.getIdJugador() == idJugador) {
                return true;
            }
        }
        return false;
    }

    /**
     * Counts the matchdays a player still has to serve, adding up all their red cards.
     *
     * @param idJugador player identifier
     * @return the matchdays left
     */
    public int fechasPendientesDe(int idJugador) {
        int total = 0;
        for (Registro r : listar()) {
            if (r.getTarjeta().getIdJugador() == idJugador) {
                total += r.getFechasPendientes();
            }
        }
        return total;
    }

    /**
     * Counts the yellow or red cards of a player in the played matches.
     *
     * @param idJugador player identifier
     * @param rojas     {@code true} to count red cards, {@code false} for yellow ones
     * @return the number of cards
     */
    public int contar(int idJugador, boolean rojas) {
        int total = 0;
        for (Registro r : listar()) {
            if (r.getTarjeta().getIdJugador() == idJugador && r.getTarjeta().isRoja() == rojas) {
                total++;
            }
        }
        return total;
    }
}
