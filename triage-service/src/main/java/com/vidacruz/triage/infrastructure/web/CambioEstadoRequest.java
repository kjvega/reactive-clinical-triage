package com.vidacruz.triage.infrastructure.web;

import com.vidacruz.triage.domain.EstadoPaciente;
import jakarta.validation.constraints.NotNull;

record CambioEstadoRequest(@NotNull(message = "es obligatorio") EstadoPaciente estado) {
}
