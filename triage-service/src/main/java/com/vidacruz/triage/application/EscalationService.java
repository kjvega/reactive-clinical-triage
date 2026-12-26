package com.vidacruz.triage.application;

import com.vidacruz.triage.domain.ClinicalEvent;
import com.vidacruz.triage.domain.Patient;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class EscalationService {

    private final PatientRepository patients;
    private final ClinicalEventRepository events;
    private final Clock clock;
    private final int batchSize;

    public EscalationService(
            PatientRepository patients,
            ClinicalEventRepository events,
            Clock clock,
            @Value("${triage.escalation.batch-size}") int batchSize) {
        this.patients = patients;
        this.events = events;
        this.clock = clock;
        this.batchSize = batchSize;
    }

    /** Escala a los pacientes que superaron su tiempo máximo de espera y los devuelve. */
    @Transactional
    public Mono<List<Patient>> escalateOverdue() {
        return Mono.fromSupplier(() -> clock.instant().truncatedTo(ChronoUnit.MICROS))
                .flatMap(now -> patients.escalateOverdue(now, batchSize)
                        .flatMap(escalated -> Flux.fromIterable(escalated)
                                .concatMap(patient -> events.save(ClinicalEvent.escalation(patient, now)))
                                .then(Mono.just(escalated))));
    }
}
