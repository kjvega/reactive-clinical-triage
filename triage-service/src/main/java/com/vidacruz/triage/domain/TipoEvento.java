package com.vidacruz.triage.domain;

import java.util.Locale;

public enum TipoEvento {
    PACIENTE_REGISTRADO;

    public String codigo() {
        return name().toLowerCase(Locale.ROOT);
    }
}
