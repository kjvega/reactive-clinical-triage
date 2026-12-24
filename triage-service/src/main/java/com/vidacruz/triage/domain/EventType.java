package com.vidacruz.triage.domain;

import java.util.Locale;

public enum EventType {
    PACIENTE_REGISTRADO,
    PACIENTE_EN_CONSULTA,
    PACIENTE_ALTA,
    PACIENTE_ESCALADO;

    static EventType onEntering(PatientStatus status) {
        return switch (status) {
            case REGISTRADO -> PACIENTE_REGISTRADO;
            case EN_CONSULTA -> PACIENTE_EN_CONSULTA;
            case ALTA -> PACIENTE_ALTA;
        };
    }

    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }
}
