package com.vidacruz.triage.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Cambio clínico de un paciente. De él salen tanto la auditoría como el mensaje para otros servicios. */
public record EventoClinico(
        UUID id,
        TipoEvento tipo,
        UUID pacienteId,
        long versionPaciente,
        NivelTriaje nivel,
        Optional<EstadoPaciente> estadoAnterior,
        EstadoPaciente estadoNuevo,
        Instant ocurridoEn) {

    public static EventoClinico registro(Paciente paciente) {
        return new EventoClinico(
                UUID.randomUUID(),
                TipoEvento.PACIENTE_REGISTRADO,
                paciente.id(),
                paciente.version(),
                paciente.nivel(),
                Optional.empty(),
                paciente.estado(),
                paciente.fechaRegistro());
    }
}
