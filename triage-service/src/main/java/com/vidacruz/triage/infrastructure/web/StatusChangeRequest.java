package com.vidacruz.triage.infrastructure.web;

import com.vidacruz.triage.domain.PatientStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Component names are the public JSON contract, which is in Spanish. */
record StatusChangeRequest(@NotNull(message = "es obligatorio") @Schema(example = "EN_CONSULTA") PatientStatus estado) {
}
