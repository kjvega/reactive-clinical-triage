package com.vidacruz.triage.domain;

public enum PatientStatus {
    REGISTRADO,
    EN_CONSULTA,
    ALTA;

    public boolean canChangeTo(PatientStatus newStatus) {
        return switch (this) {
            case REGISTRADO -> newStatus == EN_CONSULTA || newStatus == ALTA;
            case EN_CONSULTA -> newStatus == ALTA;
            case ALTA -> false;
        };
    }
}
