package com.vidacruz.triage.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vidacruz.triage.application.ClinicalEventRepository;
import com.vidacruz.triage.domain.ClinicalEvent;
import com.vidacruz.triage.infrastructure.observability.CorrelationId;
import io.r2dbc.spi.Parameters;
import io.r2dbc.spi.R2dbcType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

@Repository
class ClinicalEventR2dbcRepository implements ClinicalEventRepository {

    private static final String INSERT_AUDIT = """
            INSERT INTO clinical_audit (
                event_id, patient_id, event_type, previous_status, new_status, occurred_at)
            VALUES (:eventId, :patientId, :type, :previousStatus, :newStatus, :occurredAt)
            """;

    private static final String INSERT_MESSAGE = """
            INSERT INTO outbox (event_id, message_key, payload, correlation_id)
            VALUES (:eventId, :key, CAST(:message AS jsonb), :correlationId)
            """;

    private final DatabaseClient database;
    private final ObjectMapper json;

    ClinicalEventR2dbcRepository(DatabaseClient database, ObjectMapper json) {
        this.database = database;
        this.json = json;
    }

    @Override
    public Mono<Void> save(ClinicalEvent event) {
        return insertAudit(event).then(insertMessage(event));
    }

    private Mono<Void> insertAudit(ClinicalEvent event) {
        var previousStatus = event.previousStatus().map(Enum::name).orElse(null);
        return database.sql(INSERT_AUDIT)
                .bind("eventId", event.id())
                .bind("patientId", event.patientId())
                .bind("type", event.type().code())
                .bind("previousStatus", Parameters.in(R2dbcType.VARCHAR, previousStatus))
                .bind("newStatus", event.newStatus().name())
                .bind("occurredAt", event.occurredAt())
                .then();
    }

    private Mono<Void> insertMessage(ClinicalEvent event) {
        return Mono.deferContextual(context -> {
            String correlationId = context.getOrDefault(CorrelationId.KEY, null);
            return Mono.fromCallable(() -> serialize(event))
                    .flatMap(message -> database.sql(INSERT_MESSAGE)
                            .bind("eventId", event.id())
                            .bind("key", event.patientId().toString())
                            .bind("message", message)
                            .bind("correlationId", Parameters.in(R2dbcType.VARCHAR, correlationId))
                            .then());
        });
    }

    private String serialize(ClinicalEvent event) throws JsonProcessingException {
        return json.writeValueAsString(EventMessage.from(event));
    }
}
