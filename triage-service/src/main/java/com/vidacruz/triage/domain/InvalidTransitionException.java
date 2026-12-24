package com.vidacruz.triage.domain;

public class InvalidTransitionException extends RuntimeException {

    public InvalidTransitionException(PatientStatus current, PatientStatus requested) {
        super("Un paciente en estado %s no puede pasar a %s".formatted(current, requested));
    }
}
