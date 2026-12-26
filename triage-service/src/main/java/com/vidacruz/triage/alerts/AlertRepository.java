package com.vidacruz.triage.alerts;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class AlertRepository {

    private final DatabaseClient database;

    AlertRepository(DatabaseClient database) {
        this.database = database;
    }

    /** Ignora los eventos repetidos, para alertar al equipo médico una sola vez por paciente. */
    Mono<Void> createIfAbsent(UUID patientId, String level, Instant escalatedAt) {
        return database.sql("""
                        INSERT INTO alerts (patient_id, level, escalated_at)
                        VALUES (:patientId, :level, :escalatedAt)
                        ON CONFLICT (patient_id) DO NOTHING
                        """)
                .bind("patientId", patientId)
                .bind("level", level)
                .bind("escalatedAt", escalatedAt)
                .then();
    }

    /**
     * Toma las alertas pendientes y programa su siguiente intento antes de enviarlas. Si el proceso muere durante
     * el envío, la alerta se reintenta, y mientras tanto ninguna otra réplica la toma.
     */
    Mono<List<Alert>> claimDue(int limit) {
        return database.sql("""
                        UPDATE alerts
                        SET attempts = attempts + 1,
                            next_attempt_at = now()
                                + least(interval '30 seconds' * power(2, least(attempts, 10)), interval '10 minutes')
                        WHERE patient_id IN (
                            SELECT patient_id FROM alerts
                            WHERE sent_at IS NULL AND next_attempt_at <= now()
                            ORDER BY escalated_at
                            LIMIT :limit
                            FOR UPDATE SKIP LOCKED)
                        RETURNING patient_id, level, escalated_at, attempts, sent_at
                        """)
                .bind("limit", limit)
                .mapProperties(Alert.class)
                .all()
                .collectList();
    }

    Mono<Void> markSent(UUID patientId) {
        return database.sql("UPDATE alerts SET sent_at = now() WHERE patient_id = :patientId")
                .bind("patientId", patientId)
                .then();
    }

    Flux<Alert> latest(int limit) {
        return database.sql("""
                        SELECT patient_id, level, escalated_at, attempts, sent_at
                        FROM alerts ORDER BY escalated_at DESC LIMIT :limit
                        """)
                .bind("limit", limit)
                .mapProperties(Alert.class)
                .all();
    }
}
