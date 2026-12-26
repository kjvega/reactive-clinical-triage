package com.vidacruz.assistant.emergency;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

/** Campos del evento público de triaje que necesita esta vista. */
record PatientEvent(
        @JsonProperty("pacienteId") UUID patientId,
        @JsonProperty("versionPaciente") long patientVersion,
        @JsonProperty("nivel") TriageLevel level,
        @JsonProperty("estado") String status) {

    PatientEvent {
        if (patientId == null || patientVersion < 1 || level == null || status == null) {
            throw new IllegalArgumentException("Incomplete triage event");
        }
    }

    boolean isActive() {
        return !"ALTA".equals(status);
    }
}
