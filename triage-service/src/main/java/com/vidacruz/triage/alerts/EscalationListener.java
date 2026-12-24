package com.vidacruz.triage.alerts;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class EscalationListener {

    private static final Duration DATABASE_TIMEOUT = Duration.ofSeconds(10);

    private final AlertRepository alerts;
    private final ObjectMapper json;

    EscalationListener(AlertRepository alerts, ObjectMapper json) {
        this.alerts = alerts;
        this.json = json;
    }

    /**
     * Blocks the Kafka consumer thread, never the event loop. This way the offset is committed only after
     * the alert is stored, and no more messages are read than can be stored.
     */
    @KafkaListener(topics = "triaje.eventos", groupId = "triage-alerts")
    void onEvent(String message) throws JsonProcessingException {
        var event = json.readValue(message, EscalationEvent.class);
        if (event.isEscalation()) {
            alerts.createIfAbsent(event.pacienteId(), event.nivel(), event.ocurridoEn()).block(DATABASE_TIMEOUT);
        }
    }

    /** Fields of the public event that this module needs; the rest are ignored. */
    record EscalationEvent(String tipo, UUID pacienteId, String nivel, Instant ocurridoEn) {

        boolean isEscalation() {
            return "paciente_escalado".equals(tipo);
        }
    }
}
