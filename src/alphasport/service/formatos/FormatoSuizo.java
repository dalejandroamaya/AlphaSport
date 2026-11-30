package alphasport.service.formatos;

import java.util.ArrayList;
import alphasport.service.MotorCampeonato;
import alphasport.model.Campeonato;
import alphasport.model.ConfiguracionTorneo;
import alphasport.model.Fase;

/**
 * Swiss-system format, as in the Champions League league phase since 2024: one table, but each team plays a
 * limited number of rounds. Round 1 pairs the top half of the draw with the bottom half; from round 2 teams with
 * similar points that have not met are paired. At the end the top teams go straight through and the middle zone
 * plays a play-off.
 */
public class FormatoSuizo extends FormatoCampeonato {

    @Override
    public String validar(Campeonato campeonato) {
        ConfiguracionTorneo cfg = campeonato.getConfiguracion();
        int n = campeonato.getEquiposActivos().size();
        int directos = cfg.getDirectosSuizo();
        int repechaje = cfg.getRepechajeSuizo();
        if (n < 3) {
            return "El sistema suizo necesita al menos 3 equipos.";
        }
        if (cfg.getRondasSuizo() < 1) {
            return "Debe haber al menos 1 ronda.";
        }
        if (directos < 0 || repechaje < 0 || repechaje % 2 != 0) {
            return "Los equipos del repechaje deben ser un numero par.";
        }
        if (directos + repechaje > n) {
            return "Directos + repechaje (" + (directos + repechaje) + ") supera los " + n + " equipos.";
        }
        if (directos + repechaje / 2 < 2) {
            return "A la fase final deben llegar al menos 2 equipos.";
        }
        return null;
    }

    @Override
    public Fase crearPrimeraFase(Campeonato campeonato, MotorCampeonato motor) {
        return motor.crearFaseSuiza("Fase de liga (suizo)", motor.sembrar(campeonato.getEquiposActivos()),
                campeonato.getConfiguracion().getRondasSuizo());
    }

    @Override
    public Fase crearSiguienteFase(Campeonato campeonato, MotorCampeonato motor, int indiceFaseTerminada) {
        ConfiguracionTorneo cfg = campeonato.getConfiguracion();
        int directos = cfg.getDirectosSuizo();
        int repechaje = cfg.getRepechajeSuizo();
        ArrayList<Integer> tabla = MotorCampeonato.ids(motor.tablaDeFase(0));

        if (indiceFaseTerminada == 0 && repechaje > 0) {
            ArrayList<Integer> zonaMedia = new ArrayList<>(tabla.subList(directos, directos + repechaje));
            return motor.crearFaseEliminatoria("Repechaje", zonaMedia, cfg.isEliminatoriaIdaYVuelta(), false, false, 1);
        }
        if (indiceFaseTerminada == 0 || (indiceFaseTerminada == 1 && repechaje > 0)) {
            ArrayList<Integer> sembrados = new ArrayList<>(tabla.subList(0, directos));
            if (repechaje > 0) {
                Fase faseRepechaje = campeonato.getFases().get(1);
                ArrayList<Integer> ganadores = motor.ganadoresDeRonda(faseRepechaje, 1, 1);
                // Play-off winners are seeded by their position in the table.
                ganadores.sort((a, b) -> Integer.compare(tabla.indexOf(a), tabla.indexOf(b)));
                sembrados.addAll(ganadores);
            }
            return motor.crearFaseEliminatoria("Fase final", sembrados, cfg.isEliminatoriaIdaYVuelta(),
                    cfg.isFinalUnica(), false, 0);
        }
        return null;
    }
}
