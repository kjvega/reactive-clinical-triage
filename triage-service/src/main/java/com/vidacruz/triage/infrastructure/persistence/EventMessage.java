package com.vidacruz.triage.infrastructure.persistence;

import com.vidacruz.triage.domain.ClinicalEvent;
import com.vidacruz.triage.domain.PatientStatus;
import com.vidacruz.triage.domain.TriageLevel;
import java.time.Instant;
import java.util.UUID;

/**
 * Public event contract; component names are its JSON fields. It leaves out the name, complaint and
 * vital signs so that personal data does not spread to other services.
 */
record EventMessage(
        int versionEsquema,
        UUID eventoId,
        String tipo,
        UUID pacienteId,
        long versionPaciente,
        TriageLevel nivel,
        PatientStatus estado,
        Instant ocurridoEn) {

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
