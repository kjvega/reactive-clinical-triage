package com.vidacruz.triage.infrastructure.outbox;

import java.util.List;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

@Repository
class OutboxRepository {

    private static final long PUBLISHING_LOCK = 7_201_001L;

    private final DatabaseClient database;

    OutboxRepository(DatabaseClient database) {
        this.database = database;
    }

    /**
     * Mantiene el bloqueo hasta que termina la transacción. Si varias réplicas publicaran a la vez, los mensajes de
     * un paciente podrían llegar desordenados.
     */
    Mono<Boolean> acquirePublishingLock() {
        return database.sql("SELECT pg_try_advisory_xact_lock(:lock)")
                .bind("lock", PUBLISHING_LOCK)
                .mapValue(Boolean.class)
                .one();
    }

    Mono<List<PendingMessage>> pending(int limit) {
        return database.sql("""
                        SELECT id, message_key AS key, payload::text AS payload, correlation_id FROM outbox
                        WHERE published_at IS NULL ORDER BY id LIMIT :limit
                        """)
                .bind("limit", limit)
                .mapProperties(PendingMessage.class)
                .all()
                .collectList();
    }

    Mono<Void> markPublished(PendingMessage message) {
        return database.sql("UPDATE outbox SET published_at = now() WHERE id = :id")
                .bind("id", message.id())
                .then();
    }
}
