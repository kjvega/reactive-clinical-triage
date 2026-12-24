package com.vidacruz.triage.infrastructure.web;

import com.vidacruz.triage.domain.EstadoPaciente;
import com.vidacruz.triage.domain.NivelTriaje;
import com.vidacruz.triage.domain.Paciente;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

record RegistroPacienteResponse(
        UUID id, NivelTriaje nivel, long slaMinutos, EstadoPaciente estado, Instant fechaRegistro) {

    static RegistroPacienteResponse desde(Paciente paciente) {
        return new RegistroPacienteResponse(
                paciente.id(),
                paciente.nivel(),
                minutosRedondeadosHaciaArriba(paciente.sla()),
                paciente.estado(),
                paciente.fechaRegistro());
    }

    /** Un SLA configurado en segundos se informa como 1 minuto, nunca como 0. */
    private static long minutosRedondeadosHaciaArriba(Duration sla) {
        return Math.ceilDiv(sla.toMillis(), Duration.ofMinutes(1).toMillis());
    }
}
