package com.vidacruz.triage.infrastructure.web;

import com.vidacruz.triage.domain.Patient;
import com.vidacruz.triage.domain.PatientStatus;
import com.vidacruz.triage.domain.TriageLevel;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** Component names are the public JSON contract, which is in Spanish. */
record PatientRegistrationResponse(
        UUID id, TriageLevel nivel, long slaMinutos, PatientStatus estado, Instant fechaRegistro) {

    static PatientRegistrationResponse from(Patient patient) {
        return new PatientRegistrationResponse(
                patient.id(),
                patient.level(),
                toMinutesRoundingUp(patient.sla()),
                patient.status(),
                patient.registeredAt());
    }

    /** An SLA configured in seconds is reported as 1 minute, never as 0. */
    private static long toMinutesRoundingUp(Duration sla) {
        return Math.ceilDiv(sla.toMillis(), Duration.ofMinutes(1).toMillis());
    }
}
