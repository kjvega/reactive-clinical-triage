package com.vidacruz.triage.infrastructure.persistence;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.vidacruz.triage.domain.ClinicalEvent;
import com.vidacruz.triage.domain.PatientStatus;
import com.vidacruz.triage.domain.TriageLevel;
import java.time.Instant;
import java.util.UUID;

/**
 * Contrato público de los eventos. No incluye el nombre, la queja ni los signos vitales, para no difundir datos
 * personales a otros servicios.
 */
record EventMessage(
        @JsonProperty("versionEsquema") int schemaVersion,
        @JsonProperty("eventoId") UUID eventId,
        @JsonProperty("tipo") String type,
        @JsonProperty("pacienteId") UUID patientId,
        @JsonProperty("versionPaciente") long patientVersion,
        @JsonProperty("nivel") TriageLevel level,
        @JsonProperty("estado") PatientStatus status,
        @JsonProperty("ocurridoEn") Instant occurredAt) {

    private static final int SCHEMA_VERSION = 1;

    static EventMessage from(ClinicalEvent event) {
        return new EventMessage(
                SCHEMA_VERSION,
                event.id(),
                event.type().code(),
                event.patientId(),
                event.patientVersion(),
                event.level(),
                event.newStatus(),
                event.occurredAt());
    }
}
