package com.vidacruz.triage.application;

import com.vidacruz.triage.domain.ClasificadorTriaje;
import com.vidacruz.triage.domain.DatosIngreso;
import com.vidacruz.triage.domain.EstadoPaciente;
import com.vidacruz.triage.domain.EventoClinico;
import com.vidacruz.triage.domain.Paciente;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

@Service
public class PacienteService {

    private final ClasificadorTriaje clasificador;
    private final SlaPorNivel slaPorNivel;
    private final PacienteRepository pacientes;
    private final EventoClinicoRepository eventos;
    private final Clock reloj;

    public PacienteService(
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

    @Transactional
    public Mono<Paciente> cambiarEstado(UUID id, EstadoPaciente nuevo) {
        return pacientes.buscarYBloquear(id)
                .switchIfEmpty(Mono.error(() -> new PacienteNoEncontradoException(id)))
                .flatMap(anterior -> {
                    var actual = anterior.cambiarEstado(nuevo, ahora());
                    return pacientes.actualizarEstado(actual)
                            .then(Mono.defer(() -> eventos.guardar(EventoClinico.cambioDeEstado(anterior, actual))))
                            .thenReturn(actual);
                });
    }

    public Mono<Paciente> buscar(UUID id) {
        return pacientes.buscar(id)
                .switchIfEmpty(Mono.error(() -> new PacienteNoEncontradoException(id)));
    }

    private Paciente clasificarIngreso(DatosIngreso ingreso) {
        var nivel = clasificador.clasificar(ingreso.signos(), ingreso.quejaPrincipal());
        return Paciente.registrar(ingreso, nivel, slaPorNivel.para(nivel), ahora());
    }

    /** PostgreSQL guarda microsegundos; sin truncar, la respuesta y la base diferirían. */
    private Instant ahora() {
        return reloj.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
