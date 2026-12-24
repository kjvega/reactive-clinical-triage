package com.vidacruz.triage.domain;

public class TransicionInvalidaException extends RuntimeException {

    public TransicionInvalidaException(EstadoPaciente actual, EstadoPaciente solicitado) {
        super("Un paciente en estado %s no puede pasar a %s".formatted(actual, solicitado));
    }
}
