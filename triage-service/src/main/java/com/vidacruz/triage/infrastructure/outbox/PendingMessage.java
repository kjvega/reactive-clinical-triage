package com.vidacruz.triage.infrastructure.outbox;

record PendingMessage(long id, String key, String payload) {
}
