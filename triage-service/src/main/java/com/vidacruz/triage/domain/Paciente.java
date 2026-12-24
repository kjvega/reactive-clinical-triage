package com.vidacruz.triage.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public record Paciente(
        UUID id,
        DatosIngreso ingreso,
        NivelTriaje nivel,
        EstadoPaciente estado,
        Instant estadoDesde,
        boolean escalado,
        Instant fechaRegistro,
        Instant slaVenceEn,
        long version) {

    public static Paciente registrar(DatosIngreso ingreso, NivelTriaje nivel, Duration sla, Instant ahora) {
        return new Paciente(
                UUID.randomUUID(), ingreso, nivel, EstadoPaciente.REGISTRADO, ahora, false, ahora, ahora.plus(sla), 1);
    }

    public Paciente cambiarEstado(EstadoPaciente nuevo, Instant ahora) {
        if (!estado.puedeCambiarA(nuevo)) {
            throw new TransicionInvalidaException(estado, nuevo);
        }
        return new Paciente(id, ingreso, nivel, nuevo, ahora, escalado, fechaRegistro, slaVenceEn, version + 1);
    }

    public Duration sla() {
        return Duration.between(fechaRegistro, slaVenceEn);
    }

    public Duration tiempoEnEstado(Instant ahora) {
        return Duration.between(estadoDesde, ahora);
    }
}
