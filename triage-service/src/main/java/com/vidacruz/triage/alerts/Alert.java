package com.vidacruz.triage.alerts;

import java.time.Instant;
import java.util.UUID;

record Alert(UUID patientId, String level, Instant escalatedAt, int attempts, Instant sentAt) {
}
