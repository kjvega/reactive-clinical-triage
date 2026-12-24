package com.vidacruz.triage.application;

import com.vidacruz.triage.domain.Paciente;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface PacienteRepository {

    Mono<Void> insertar(Paciente paciente);

    Mono<Paciente> buscar(UUID id);

    /** Bloquea al paciente hasta que termine la transacción para que sus cambios ocurran de uno en uno. */
    Mono<Paciente> buscarYBloquear(UUID id);

    Mono<Void> actualizarEstado(Paciente paciente);
}
