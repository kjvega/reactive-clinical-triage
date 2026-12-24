package com.vidacruz.triage.application;

import com.vidacruz.triage.domain.Paciente;
import reactor.core.publisher.Mono;

public interface PacienteRepository {

    Mono<Void> insertar(Paciente paciente);
}
