package com.vidacruz.triage.application;

import com.vidacruz.triage.domain.Patient;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface PatientRepository {

    Mono<Void> insert(Patient patient);

    Mono<Patient> find(UUID id);

    /** Locks the patient until the transaction ends so that its changes happen one at a time. */
    Mono<Patient> findForUpdate(UUID id);

    Mono<Void> updateStatus(Patient patient);

    /** Marks as escalated the patients still waiting whose deadline is before {@code now}. */
    Mono<List<Patient>> escalateOverdue(Instant now, int limit);
}
