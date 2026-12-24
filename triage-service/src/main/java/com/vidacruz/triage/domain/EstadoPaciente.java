package com.vidacruz.triage.domain;

public enum EstadoPaciente {
    REGISTRADO,
    EN_CONSULTA,
    ALTA;

    public boolean puedeCambiarA(EstadoPaciente nuevo) {
        return switch (this) {
            case REGISTRADO -> nuevo == EN_CONSULTA || nuevo == ALTA;
            case EN_CONSULTA -> nuevo == ALTA;
            case ALTA -> false;
        };
    }
}
