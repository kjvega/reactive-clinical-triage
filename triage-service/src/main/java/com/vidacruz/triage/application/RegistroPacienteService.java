package com.vidacruz.triage.application;

import com.vidacruz.triage.domain.ClasificadorTriaje;
import com.vidacruz.triage.domain.DatosIngreso;
import com.vidacruz.triage.domain.EventoClinico;
import com.vidacruz.triage.domain.Paciente;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

@Service
public class RegistroPacienteService {

    private final ClasificadorTriaje clasificador;
    private final SlaPorNivel slaPorNivel;
    private final PacienteRepository pacientes;
    private final EventoClinicoRepository eventos;
    private final Clock reloj;

    public RegistroPacienteService(
            ClasificadorTriaje clasificador,
            SlaPorNivel slaPorNivel,
            PacienteRepository pacientes,
            EventoClinicoRepository eventos,
            Clock reloj) {
        this.clasificador = clasificador;
        this.slaPorNivel = slaPorNivel;
        this.pacientes = pacientes;
        this.eventos = eventos;
        this.reloj = reloj;
    }

    @Transactional
    public Mono<Paciente> registrar(DatosIngreso ingreso) {
        return Mono.fromSupplier(() -> clasificarIngreso(ingreso))
                .flatMap(paciente -> pacientes.insertar(paciente)
                        .then(Mono.defer(() -> eventos.guardar(EventoClinico.registro(paciente))))
                        .thenReturn(paciente));
    }

    private Paciente clasificarIngreso(DatosIngreso ingreso) {
        var nivel = clasificador.clasificar(ingreso.signos(), ingreso.quejaPrincipal());
        // PostgreSQL guarda microsegundos; sin truncar, la respuesta y la base diferirían.
        var ahora = reloj.instant().truncatedTo(ChronoUnit.MICROS);
        return Paciente.registrar(ingreso, nivel, slaPorNivel.para(nivel), ahora);
    }
}
