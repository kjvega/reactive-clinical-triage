package com.vidacruz.triage.infrastructure.scheduling;

import com.vidacruz.triage.application.EscalationService;
import com.vidacruz.triage.domain.Patient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
class SlaMonitor {

    private static final Logger log = LoggerFactory.getLogger(SlaMonitor.class);

    private final EscalationService escalation;

    SlaMonitor(EscalationService escalation) {
        this.escalation = escalation;
    }

    @Scheduled(fixedDelayString = "${triage.escalation.interval}")
    Mono<Void> checkWaitingPatients() {
        return escalation.escalateOverdue()
                .doOnNext(escalated -> escalated.forEach(this::logEscalation))
                .then()
                .onErrorResume(error -> {
                    log.error("Could not check waiting patients; retrying in the next cycle", error);
                    return Mono.empty();
                });
    }

    private void logEscalation(Patient patient) {
        log.warn("Patient {} with level {} was escalated", patient.id(), patient.level());
    }
}
