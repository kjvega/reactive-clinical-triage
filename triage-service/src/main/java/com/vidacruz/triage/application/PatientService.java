package com.vidacruz.triage.application;

import com.vidacruz.triage.domain.ClinicalEvent;
import com.vidacruz.triage.domain.IntakeData;
import com.vidacruz.triage.domain.Patient;
import com.vidacruz.triage.domain.PatientStatus;
import com.vidacruz.triage.domain.TriageClassifier;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

@Service
public class PatientService {

    private final TriageClassifier classifier;
    private final SlaPolicy slaPolicy;
    private final PatientRepository patients;
    private final ClinicalEventRepository events;
    private final Clock clock;

    public PatientService(
            TriageClassifier classifier,
            SlaPolicy slaPolicy,
            PatientRepository patients,
            ClinicalEventRepository events,
            Clock clock) {
        this.classifier = classifier;
        this.slaPolicy = slaPolicy;
        this.patients = patients;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public Mono<Patient> register(IntakeData intake) {
        return Mono.fromSupplier(() -> classifyIntake(intake))
                .flatMap(patient -> patients.insert(patient)
                        .then(Mono.defer(() -> events.save(ClinicalEvent.registration(patient))))
                        .thenReturn(patient));
    }

    @Transactional
    public Mono<Patient> changeStatus(UUID id, PatientStatus newStatus) {
        return patients.findForUpdate(id)
                .switchIfEmpty(Mono.error(() -> new PatientNotFoundException(id)))
                .flatMap(previous -> {
                    var current = previous.changeStatus(newStatus, now());
                    return patients.updateStatus(current)
                            .then(Mono.defer(() -> events.save(ClinicalEvent.statusChange(previous, current))))
                            .thenReturn(current);
                });
    }

    public Mono<Patient> find(UUID id) {
        return patients.find(id)
                .switchIfEmpty(Mono.error(() -> new PatientNotFoundException(id)));
    }

    private Patient classifyIntake(IntakeData intake) {
        var level = classifier.classify(intake.vitalSigns(), intake.chiefComplaint());
        return Patient.register(intake, level, slaPolicy.forLevel(level), now());
    }

    /** PostgreSQL stores microseconds; without truncating, the response and the database would differ. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
