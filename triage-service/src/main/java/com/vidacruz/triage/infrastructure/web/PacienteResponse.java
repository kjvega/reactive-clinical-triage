package com.vidacruz.triage.infrastructure.web;

import com.vidacruz.triage.domain.EstadoPaciente;
import com.vidacruz.triage.domain.NivelTriaje;
import com.vidacruz.triage.domain.Paciente;
import com.vidacruz.triage.domain.SignosVitales;
import java.time.Instant;
import java.util.UUID;

record PacienteResponse(
        UUID id,
        String nombreCompleto,
        int edad,
        SignosVitales signosVitales,
        String quejaPrincipal,
        NivelTriaje nivel,
        EstadoPaciente estado,
        boolean escalado,
        Instant fechaRegistro,
        Instant slaVenceEn,
        Instant estadoDesde,
        long segundosEnEstado) {

    static PacienteResponse desde(Paciente paciente, Instant ahora) {
        var ingreso = paciente.ingreso();
        return new PacienteResponse(
                paciente.id(),
                ingreso.nombreCompleto(),
                ingreso.edad(),
                ingreso.signos(),
                ingreso.quejaPrincipal(),
                paciente.nivel(),
                paciente.estado(),
                paciente.escalado(),
                paciente.fechaRegistro(),
                paciente.slaVenceEn(),
                paciente.estadoDesde(),
                paciente.tiempoEnEstado(ahora).toSeconds());
    }
}
