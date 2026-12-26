package com.vidacruz.triage.application;

import com.vidacruz.triage.domain.Patient;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface PatientRepository {

    Mono<Void> insert(Patient patient);

    Mono<Patient> find(UUID id);

    /** Bloquea al paciente hasta que termina la transacción, para que sus cambios ocurran de uno en uno. */
    Mono<Patient> findForUpdate(UUID id);

    Mono<Void> updateStatus(Patient patient);

    /** Marca como escalados a los pacientes que siguen esperando y cuyo plazo venció antes de {@code now}. */
    Mono<List<Patient>> escalateOverdue(Instant now, int limit);
}
