package com.vidacruz.assistant.emergency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.ConsumerSeekAware;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/**
 * Bloquea el hilo del consumidor de Kafka, nunca el event loop. Así los eventos de cada paciente conservan su orden
 * y, si Redis va lento, lo pendiente se acumula en Kafka y no en memoria.
 */
@Component
class TriageEventListener implements ConsumerSeekAware {

    static final String LISTENER_ID = "emergency-view";

    private static final Logger log = LoggerFactory.getLogger(TriageEventListener.class);
    private static final Duration REDIS_TIMEOUT = Duration.ofSeconds(10);

    private final EmergencyView view;
    private final ObjectMapper json;

    TriageEventListener(EmergencyView view, ObjectMapper json) {
        this.view = view;
        this.json = json;
    }

    @KafkaListener(id = LISTENER_ID, topics = "triaje.eventos", groupId = "assistant-emergency-view")
    void onEvent(String message, @Header(KafkaHeaders.RECEIVED_PARTITION) int partition)
            throws JsonProcessingException {
        var event = json.readValue(message, PatientEvent.class);
        view.apply(event, partition).block(REDIS_TIMEOUT);
        log.info("Processed version {} of patient {}", event.patientVersion(), event.patientId());
    }

    /** Kafka recuerda lo leído aunque Redis lo haya perdido; por eso se releen las particiones sin datos. */
    @Override
    public void onPartitionsAssigned(Map<TopicPartition, Long> assignments, ConsumerSeekCallback callback) {
        var toRebuild = assignments.keySet().stream()
                .filter(assigned -> !hasDataFrom(assigned.partition()))
                .toList();
        if (!toRebuild.isEmpty()) {
            log.info("Rebuilding the emergency view from {}", toRebuild);
            callback.seekToBeginning(List.copyOf(toRebuild));
        }
    }

    /** Si Redis no responde, releer todo es seguro, porque los eventos antiguos se ignoran. */
    private boolean hasDataFrom(int partition) {
        return Boolean.TRUE.equals(view.hasDataFrom(partition).onErrorReturn(false).block(REDIS_TIMEOUT));
    }
}
