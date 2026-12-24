package com.vidacruz.triage.infrastructure.web;

import com.vidacruz.triage.domain.DatosIngreso;
import com.vidacruz.triage.domain.SignosVitales;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import org.hibernate.validator.constraints.Range;

record RegistroPacienteRequest(
        @NotNull(message = OBLIGATORIO)
        @Size(min = 3, max = 100, message = "debe tener entre 3 y 100 caracteres")
        String nombreCompleto,

        @NotNull(message = OBLIGATORIO)
        @Range(min = 0, max = 120, message = "debe estar entre 0 y 120 años")
        Integer edad,

        @NotNull(message = OBLIGATORIO)
        @Range(min = 20, max = 250, message = "debe estar entre 20 y 250 bpm")
        Integer frecuenciaCardiaca,

        @NotNull(message = OBLIGATORIO)
        @Range(min = 60, max = 260, message = "debe estar entre 60 y 260 mmHg")
        Integer presionSistolica,

        @NotNull(message = OBLIGATORIO)
        @Range(min = 30, max = 160, message = "debe estar entre 30 y 160 mmHg")
        Integer presionDiastolica,

        @NotNull(message = OBLIGATORIO)
        @Range(min = 70, max = 100, message = "debe estar entre 70 y 100 %")
        Integer spo2,

        @NotNull(message = OBLIGATORIO)
        @DecimalMin(value = "34.0", message = RANGO_TEMPERATURA)
        @DecimalMax(value = "42.0", message = RANGO_TEMPERATURA)
        @Digits(integer = 2, fraction = 2, message = "admite como máximo 2 decimales")
        BigDecimal temperatura,

        @NotNull(message = OBLIGATORIO)
        @Range(min = 0, max = 10, message = "debe estar entre 0 y 10")
        Integer dolor,

        @NotNull(message = OBLIGATORIO)
        @Range(min = 3, max = 15, message = "debe estar entre 3 y 15")
        Integer gcs,

        @NotBlank(message = OBLIGATORIO)
        @Size(max = 500, message = "debe tener como máximo 500 caracteres")
        String quejaPrincipal) {

    private static final String OBLIGATORIO = "es obligatorio";
    private static final String RANGO_TEMPERATURA = "debe estar entre 34.0 y 42.0 °C";

    RegistroPacienteRequest {
        nombreCompleto = nombreCompleto == null ? null : nombreCompleto.strip();
        quejaPrincipal = quejaPrincipal == null ? null : quejaPrincipal.strip();
    }

    DatosIngreso aDatosIngreso() {
        var signos = new SignosVitales(
                frecuenciaCardiaca, presionSistolica, presionDiastolica, spo2, temperatura, dolor, gcs);
        return new DatosIngreso(nombreCompleto, edad, signos, quejaPrincipal);
    }
}
