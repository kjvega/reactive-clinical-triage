package com.vidacruz.triage.infrastructure.scheduling;

import com.vidacruz.triage.application.EscalationService;
import com.vidacruz.triage.domain.Patient;
import com.vidacruz.triage.infrastructure.observability.CorrelationId;
import com.vidacruz.triage.infrastructure.observability.TriageMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
class SlaMonitor {

    private static final Logger log = LoggerFactory.getLogger(SlaMonitor.class);

    private final EscalationService escalation;
    private final TriageMetrics metrics;

    SlaMonitor(EscalationService escalation, TriageMetrics metrics) {
        this.escalation = escalation;
        this.metrics = metrics;
    }

    @Scheduled(fixedDelayString = "${triage.escalation.interval}")
    Mono<Void> checkWaitingPatients() {
        return escalation.escalateOverdue()
                .doOnNext(escalated -> escalated.forEach(this::report))
                .then()
                .onErrorResume(error -> {
                    log.error("Could not check waiting patients; retrying in the next cycle", error);
                    return Mono.<Void>empty();
                })
                .contextWrite(context -> context.put(CorrelationId.KEY, CorrelationId.create()));
    }

    private void report(Patient patient) {
        metrics.patientEscalated(patient.level());
        log.warn("Patient {} with level {} was escalated", patient.id(), patient.level());
    }
}
