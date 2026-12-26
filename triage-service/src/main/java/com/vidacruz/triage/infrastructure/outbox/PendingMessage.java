package com.vidacruz.triage.infrastructure.outbox;

import com.vidacruz.triage.infrastructure.observability.CorrelationId;
import java.nio.charset.StandardCharsets;
import org.apache.kafka.clients.producer.ProducerRecord;

/** El identificador de correlación es nulo en los mensajes guardados antes de que existiera. */
record PendingMessage(long id, String key, String payload, String correlationId) {

    ProducerRecord<String, String> toKafka() {
        var message = new ProducerRecord<>(EventTopic.NAME, key, payload);
        if (correlationId != null) {
            message.headers().add(CorrelationId.KEY, correlationId.getBytes(StandardCharsets.UTF_8));
        }
        return message;
    }
}
