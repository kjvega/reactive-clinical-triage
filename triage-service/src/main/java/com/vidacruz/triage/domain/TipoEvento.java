package com.vidacruz.triage.domain;

import java.util.Locale;

public enum TipoEvento {
    PACIENTE_REGISTRADO,
    PACIENTE_EN_CONSULTA,
    PACIENTE_ALTA;

    static TipoEvento alEntrarEn(EstadoPaciente estado) {
        return switch (estado) {
            case REGISTRADO -> PACIENTE_REGISTRADO;
            case EN_CONSULTA -> PACIENTE_EN_CONSULTA;
            case ALTA -> PACIENTE_ALTA;
        };
    }

    public String codigo() {
        return name().toLowerCase(Locale.ROOT);
    }
}
