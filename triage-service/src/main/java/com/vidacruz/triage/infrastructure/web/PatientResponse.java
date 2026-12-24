package com.vidacruz.triage.infrastructure.web;

import com.vidacruz.triage.domain.Patient;
import com.vidacruz.triage.domain.PatientStatus;
import com.vidacruz.triage.domain.TriageLevel;
import com.vidacruz.triage.domain.VitalSigns;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Component names are the public JSON contract, which is in Spanish. */
record PatientResponse(
        UUID id,
        String nombreCompleto,
        int edad,
        VitalSignsResponse signosVitales,
        String quejaPrincipal,
        TriageLevel nivel,
        PatientStatus estado,
        boolean escalado,
        Instant fechaRegistro,
        Instant slaVenceEn,
        Instant estadoDesde,
        long segundosEnEstado) {

    record VitalSignsResponse(
            int frecuenciaCardiaca,
            int presionSistolica,
            int presionDiastolica,
            int spo2,
            BigDecimal temperatura,
            int dolor,
            int gcs) {

        static VitalSignsResponse from(VitalSigns vitalSigns) {
            return new VitalSignsResponse(
                    vitalSigns.heartRate(),
                    vitalSigns.systolicPressure(),
                    vitalSigns.diastolicPressure(),
                    vitalSigns.spo2(),
                    vitalSigns.temperature(),
                    vitalSigns.pain(),
                    vitalSigns.gcs());
        }
    }

    static PatientResponse from(Patient patient, Instant now) {
        var intake = patient.intake();
        return new PatientResponse(
                patient.id(),
                intake.fullName(),
                intake.age(),
                VitalSignsResponse.from(intake.vitalSigns()),
                intake.chiefComplaint(),
                patient.level(),
                patient.status(),
                patient.escalated(),
                patient.registeredAt(),
                patient.slaDueAt(),
                patient.statusSince(),
                patient.timeInStatus(now).toSeconds());
    }
}
