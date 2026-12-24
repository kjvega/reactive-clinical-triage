package com.vidacruz.triage.infrastructure.web;

import com.vidacruz.triage.domain.PatientStatus;
import jakarta.validation.constraints.NotNull;

/** Component names are the public JSON contract, which is in Spanish. */
record StatusChangeRequest(@NotNull(message = "es obligatorio") PatientStatus estado) {
}
