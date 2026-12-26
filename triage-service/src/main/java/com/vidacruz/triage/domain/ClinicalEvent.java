package com.vidacruz.triage.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Un cambio clínico de un paciente. De él salen la entrada de auditoría y el mensaje para otros servicios. */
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

    /** Escalar activa una marca: el paciente sigue esperando en el mismo estado. */
    public static ClinicalEvent escalation(Patient patient, Instant occurredAt) {
        return new ClinicalEvent(
                UUID.randomUUID(),
                EventType.PACIENTE_ESCALADO,
                patient.id(),
                patient.version(),
                patient.level(),
                Optional.of(patient.status()),
                patient.status(),
                occurredAt);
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
