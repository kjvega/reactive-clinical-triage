package com.vidacruz.assistant.emergency;

import java.util.UUID;

/** Fields of the public triage event that this view needs; names follow its JSON contract. */
record PatientEvent(UUID pacienteId, long versionPaciente, TriageLevel nivel, String estado) {

    PatientEvent {
        if (pacienteId == null || versionPaciente < 1 || nivel == null || estado == null) {
            throw new IllegalArgumentException("Incomplete triage event");
        }
    }

    boolean isActive() {
        return !"ALTA".equals(estado);
    }
}
