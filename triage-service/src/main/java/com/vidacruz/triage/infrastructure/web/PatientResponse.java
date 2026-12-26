package com.vidacruz.triage.infrastructure.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.vidacruz.triage.domain.Patient;
import com.vidacruz.triage.domain.PatientStatus;
import com.vidacruz.triage.domain.TriageLevel;
import com.vidacruz.triage.domain.VitalSigns;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

record PatientResponse(
        UUID id,
        @JsonProperty("nombreCompleto") String fullName,
        @JsonProperty("edad") int age,
        @JsonProperty("signosVitales") VitalSignsResponse vitalSigns,
        @JsonProperty("quejaPrincipal") String chiefComplaint,
        @JsonProperty("nivel") TriageLevel level,
        @JsonProperty("estado") PatientStatus status,
        @JsonProperty("escalado") boolean escalated,
        @JsonProperty("fechaRegistro") Instant registeredAt,
        @JsonProperty("slaVenceEn") Instant slaDueAt,
        @JsonProperty("estadoDesde") Instant statusSince,
        @JsonProperty("segundosEnEstado") long secondsInStatus) {

    record VitalSignsResponse(
            @JsonProperty("frecuenciaCardiaca") int heartRate,
            @JsonProperty("presionSistolica") int systolicPressure,
            @JsonProperty("presionDiastolica") int diastolicPressure,
            int spo2,
            @JsonProperty("temperatura") BigDecimal temperature,
            @JsonProperty("dolor") int pain,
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
