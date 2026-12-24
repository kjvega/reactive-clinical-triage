package com.vidacruz.triage.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public record Paciente(
        UUID id,
        DatosIngreso ingreso,
        NivelTriaje nivel,
        EstadoPaciente estado,
        Instant fechaRegistro,
        Instant slaVenceEn,
        long version) {

    public static Paciente registrar(DatosIngreso ingreso, NivelTriaje nivel, Duration sla, Instant ahora) {
        return new Paciente(
                UUID.randomUUID(), ingreso, nivel, EstadoPaciente.REGISTRADO, ahora, ahora.plus(sla), 1);
    }

    public Duration sla() {
        return Duration.between(fechaRegistro, slaVenceEn);
    }
}
