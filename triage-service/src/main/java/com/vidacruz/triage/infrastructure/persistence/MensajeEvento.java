package com.vidacruz.triage.infrastructure.persistence;

import com.vidacruz.triage.domain.EstadoPaciente;
import com.vidacruz.triage.domain.EventoClinico;
import com.vidacruz.triage.domain.NivelTriaje;
import java.time.Instant;
import java.util.UUID;

/** Contrato público del evento. No incluye nombre, queja ni signos vitales para no difundir datos personales. */
record MensajeEvento(
        int versionEsquema,
        UUID eventoId,
        String tipo,
        UUID pacienteId,
        long versionPaciente,
        NivelTriaje nivel,
        EstadoPaciente estado,
        Instant ocurridoEn) {

    private static final int VERSION_ESQUEMA = 1;

    static MensajeEvento desde(EventoClinico evento) {
        return new MensajeEvento(
                VERSION_ESQUEMA,
                evento.id(),
                evento.tipo().codigo(),
                evento.pacienteId(),
                evento.versionPaciente(),
                evento.nivel(),
                evento.estadoNuevo(),
                evento.ocurridoEn());
    }
}
