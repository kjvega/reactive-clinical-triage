package com.vidacruz.triage.domain;

import java.math.BigDecimal;

public record SignosVitales(
        int frecuenciaCardiaca,
        int presionSistolica,
        int presionDiastolica,
        int spo2,
        BigDecimal temperatura,
        int dolor,
        int gcs) {

    public SignosVitales {
        if (presionDiastolica >= presionSistolica) {
            throw new DatoInvalidoException("presionDiastolica", "debe ser menor que la presión sistólica");
        }
    }
}
