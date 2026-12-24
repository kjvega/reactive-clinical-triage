package com.vidacruz.triage.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** A clinical change of a patient. Both the audit entry and the message for other services come from it. */
public record ClinicalEvent(
        UUID id,
        EventType type,
        UUID patientId,
        long patientVersion,
        TriageLevel level,
        Optional<PatientStatus> previousStatus,
        PatientStatus newStatus,
        Instant occurredAt) {

    public static ClinicalEvent registration(Patient patient) {
        return statusEntry(patient, Optional.empty());
    }

    public static ClinicalEvent statusChange(Patient previous, Patient current) {
        return statusEntry(current, Optional.of(previous.status()));
    }

    private static ClinicalEvent statusEntry(Patient patient, Optional<PatientStatus> previousStatus) {
        return new ClinicalEvent(
                UUID.randomUUID(),
                EventType.onEntering(patient.status()),
                patient.id(),
                patient.version(),
                patient.level(),
                previousStatus,
                patient.status(),
                patient.statusSince());
    }
}
