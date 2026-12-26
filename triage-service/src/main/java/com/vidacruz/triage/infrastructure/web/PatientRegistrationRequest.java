package com.vidacruz.triage.infrastructure.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.vidacruz.triage.domain.IntakeData;
import com.vidacruz.triage.domain.VitalSigns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import org.hibernate.validator.constraints.Range;

record PatientRegistrationRequest(
        @NotNull(message = REQUIRED)
        @Size(min = 3, max = 100, message = "debe tener entre 3 y 100 caracteres")
        @Schema(example = "Ana Ruiz")
        @JsonProperty("nombreCompleto")
        String fullName,

        @NotNull(message = REQUIRED)
        @Range(min = 0, max = 120, message = "debe estar entre 0 y 120 años")
        @Schema(example = "54")
        @JsonProperty("edad")
        Integer age,

        @NotNull(message = REQUIRED)
        @Range(min = 20, max = 250, message = "debe estar entre 20 y 250 bpm")
        @Schema(example = "130")
        @JsonProperty("frecuenciaCardiaca")
        Integer heartRate,

        @NotNull(message = REQUIRED)
        @Range(min = 60, max = 260, message = "debe estar entre 60 y 260 mmHg")
        @Schema(example = "180")
        @JsonProperty("presionSistolica")
        Integer systolicPressure,

        @NotNull(message = REQUIRED)
        @Range(min = 30, max = 160, message = "debe estar entre 30 y 160 mmHg")
        @Schema(example = "110")
        @JsonProperty("presionDiastolica")
        Integer diastolicPressure,

        @NotNull(message = REQUIRED)
        @Range(min = 70, max = 100, message = "debe estar entre 70 y 100 %")
        @Schema(example = "97")
        Integer spo2,

        @NotNull(message = REQUIRED)
        @DecimalMin(value = "34.0", message = TEMPERATURE_RANGE)
        @DecimalMax(value = "42.0", message = TEMPERATURE_RANGE)
        @Digits(integer = 2, fraction = 2, message = "admite como máximo 2 decimales")
        @Schema(example = "36.8")
        @JsonProperty("temperatura")
        BigDecimal temperature,

        @NotNull(message = REQUIRED)
        @Range(min = 0, max = 10, message = "debe estar entre 0 y 10")
        @Schema(example = "8")
        @JsonProperty("dolor")
        Integer pain,

        @NotNull(message = REQUIRED)
        @Range(min = 3, max = 15, message = "debe estar entre 3 y 15")
        @Schema(example = "15")
        Integer gcs,

        @NotBlank(message = REQUIRED)
        @Size(max = 500, message = "debe tener como máximo 500 caracteres")
        @Schema(example = "Dolor torácico")
        @JsonProperty("quejaPrincipal")
        String chiefComplaint) {

    private static final String REQUIRED = "es obligatorio";
    private static final String TEMPERATURE_RANGE = "debe estar entre 34.0 y 42.0 °C";

    PatientRegistrationRequest {
        fullName = fullName == null ? null : fullName.strip();
        chiefComplaint = chiefComplaint == null ? null : chiefComplaint.strip();
    }

    IntakeData toIntakeData() {
        var vitalSigns = new VitalSigns(
                heartRate, systolicPressure, diastolicPressure, spo2, temperature, pain, gcs);
        return new IntakeData(fullName, age, vitalSigns, chiefComplaint);
    }
}
