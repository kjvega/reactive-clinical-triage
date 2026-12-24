package com.vidacruz.triage.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public record Patient(
        UUID id,
        IntakeData intake,
        TriageLevel level,
        PatientStatus status,
        Instant statusSince,
        boolean escalated,
        Instant registeredAt,
        Instant slaDueAt,
        long version) {

    public static Patient register(IntakeData intake, TriageLevel level, Duration sla, Instant now) {
        return new Patient(
                UUID.randomUUID(), intake, level, PatientStatus.REGISTRADO, now, false, now, now.plus(sla), 1);
    }

    public Patient changeStatus(PatientStatus newStatus, Instant now) {
        if (!status.canChangeTo(newStatus)) {
            throw new InvalidTransitionException(status, newStatus);
        }
        return new Patient(id, intake, level, newStatus, now, escalated, registeredAt, slaDueAt, version + 1);
    }

    public Duration sla() {
        return Duration.between(registeredAt, slaDueAt);
    }

    public Duration timeInStatus(Instant now) {
        return Duration.between(statusSince, now);
    }
}
