package com.vidacruz.triage.infrastructure.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.vidacruz.triage.domain.Patient;
import com.vidacruz.triage.domain.PatientStatus;
import com.vidacruz.triage.domain.TriageLevel;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

record PatientRegistrationResponse(
        UUID id,
        @JsonProperty("nivel") TriageLevel level,
        @JsonProperty("slaMinutos") long slaMinutes,
        @JsonProperty("estado") PatientStatus status,
        @JsonProperty("fechaRegistro") Instant registeredAt) {

    static PatientRegistrationResponse from(Patient patient) {
        return new PatientRegistrationResponse(
                patient.id(),
                patient.level(),
                toMinutesRoundingUp(patient.sla()),
                patient.status(),
                patient.registeredAt());
    }

    /** Un SLA configurado en segundos se informa como 1 minuto, nunca como 0. */
    private static long toMinutesRoundingUp(Duration sla) {
        return Math.ceilDiv(sla.toMillis(), Duration.ofMinutes(1).toMillis());
    }
}
