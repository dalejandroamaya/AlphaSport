package alphasport.service.formatos;

import alphasport.service.MotorCampeonato;
import alphasport.model.Campeonato;
import alphasport.model.ConfiguracionTorneo;
import alphasport.model.Fase;

/**
 * Knockout format: a single bracket. When the number of teams is not a power of two (4, 8, 16, 32...), the best
 * seeds go straight to the second round.
 */
public class FormatoEliminacionDirecta extends FormatoCampeonato {

    @Override
    public String validar(Campeonato campeonato) {
        return null;
    }

    @Override
    public Fase crearPrimeraFase(Campeonato campeonato, MotorCampeonato motor) {
        ConfiguracionTorneo cfg = campeonato.getConfiguracion();
        return motor.crearFaseEliminatoria("Eliminacion directa", motor.sembrar(campeonato.getEquiposActivos()),
                cfg.isEliminatoriaIdaYVuelta(), cfg.isFinalUnica(), false, 0);
    }

    @Override
    public Fase crearSiguienteFase(Campeonato campeonato, MotorCampeonato motor, int indiceFaseTerminada) {
        return null;
    }
}
