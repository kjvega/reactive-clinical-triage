package com.vidacruz.triage.infrastructure.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.vidacruz.triage.domain.PatientStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

record StatusChangeRequest(
        @NotNull(message = "es obligatorio")
        @Schema(example = "EN_CONSULTA")
        @JsonProperty("estado")
        PatientStatus status) {
}
