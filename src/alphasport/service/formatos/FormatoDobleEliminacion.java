package alphasport.service.formatos;

import alphasport.service.MotorCampeonato;
import alphasport.model.Campeonato;
import alphasport.model.Fase;

/**
 * Double-elimination format: winners' and losers' brackets, and a team is out after losing twice. Every tie is a
 * single match.
 */
public class FormatoDobleEliminacion extends FormatoCampeonato {

    @Override
    public String validar(Campeonato campeonato) {
        if (campeonato.getEquiposActivos().size() < 3) {
            return "La doble eliminacion necesita al menos 3 equipos.";
        }
        return null;
    }

    @Override
    public Fase crearPrimeraFase(Campeonato campeonato, MotorCampeonato motor) {
        return motor.crearFaseDobleEliminacion("Doble eliminacion", motor.sembrar(campeonato.getEquiposActivos()),
                campeonato.getConfiguracion().isGranFinalConReinicio());
    }

    @Override
    public Fase crearSiguienteFase(Campeonato campeonato, MotorCampeonato motor, int indiceFaseTerminada) {
        return null;
    }
}
