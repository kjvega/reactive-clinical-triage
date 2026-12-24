package com.vidacruz.triage.infrastructure.outbox;

import com.vidacruz.triage.infrastructure.observability.CorrelationId;
import java.nio.charset.StandardCharsets;
import org.apache.kafka.clients.producer.ProducerRecord;

/** The correlation id is null for messages stored before it existed. */
record PendingMessage(long id, String key, String payload, String correlationId) {

    ProducerRecord<String, String> toKafka() {
        var message = new ProducerRecord<>(EventTopic.NAME, key, payload);
        if (correlationId != null) {
            message.headers().add(CorrelationId.KEY, correlationId.getBytes(StandardCharsets.UTF_8));
        }
        return message;
    }
}
