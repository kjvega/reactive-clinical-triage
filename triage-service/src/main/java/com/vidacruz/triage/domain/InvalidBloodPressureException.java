package com.vidacruz.triage.domain;

public class InvalidBloodPressureException extends RuntimeException {

    public InvalidBloodPressureException(int systolic, int diastolic) {
        super("Diastolic pressure %d must be lower than systolic pressure %d".formatted(diastolic, systolic));
    }
}
