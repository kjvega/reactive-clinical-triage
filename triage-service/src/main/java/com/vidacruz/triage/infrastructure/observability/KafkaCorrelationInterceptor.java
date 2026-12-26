package com.vidacruz.triage.infrastructure.observability;

import java.nio.charset.StandardCharsets;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.MDC;
import org.springframework.kafka.listener.RecordInterceptor;
import org.springframework.stereotype.Component;

/** Mientras se procesa un mensaje, mantiene el identificador de correlación de la petición que lo causó. */
@Component
class KafkaCorrelationInterceptor implements RecordInterceptor<Object, Object> {

    @Override
    public ConsumerRecord<Object, Object> intercept(
            ConsumerRecord<Object, Object> message, Consumer<Object, Object> consumer) {
        var header = message.headers().lastHeader(CorrelationId.KEY);
        var received = header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
        MDC.put(CorrelationId.KEY, CorrelationId.acceptOrCreate(received));
        return message;
    }

    @Override
    public void afterRecord(ConsumerRecord<Object, Object> message, Consumer<Object, Object> consumer) {
        MDC.remove(CorrelationId.KEY);
    }
}
