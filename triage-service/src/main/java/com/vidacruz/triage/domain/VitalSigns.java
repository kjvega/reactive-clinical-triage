package com.vidacruz.triage.domain;

import java.math.BigDecimal;

public record VitalSigns(
        int heartRate,
        int systolicPressure,
        int diastolicPressure,
        int spo2,
        BigDecimal temperature,
        int pain,
        int gcs) {

    public VitalSigns {
        if (diastolicPressure >= systolicPressure) {
            throw new InvalidBloodPressureException(systolicPressure, diastolicPressure);
        }
    }
}
