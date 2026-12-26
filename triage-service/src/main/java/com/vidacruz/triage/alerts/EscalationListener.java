package com.vidacruz.triage.alerts;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class EscalationListener {

    private static final Logger log = LoggerFactory.getLogger(EscalationListener.class);
    private static final Duration DATABASE_TIMEOUT = Duration.ofSeconds(10);

    private final AlertRepository alerts;
    private final ObjectMapper json;

    EscalationListener(AlertRepository alerts, ObjectMapper json) {
        this.alerts = alerts;
        this.json = json;
    }

    /**
     * Bloquea el hilo del consumidor de Kafka, nunca el event loop. Así el offset se confirma solo después de
     * guardar la alerta, y no se leen más mensajes de los que se pueden guardar.
     */
    @KafkaListener(topics = "triaje.eventos", groupId = "triage-alerts")
    void onEvent(String message) throws JsonProcessingException {
        var event = json.readValue(message, EscalationEvent.class);
        if (event.isEscalation()) {
            log.info("Creating an alert for patient {}", event.patientId());
            alerts.createIfAbsent(event.patientId(), event.level(), event.occurredAt()).block(DATABASE_TIMEOUT);
        }
    }

    /** Campos del evento público que necesita este módulo; los demás se ignoran. */
    record EscalationEvent(
            @JsonProperty("tipo") String type,
            @JsonProperty("pacienteId") UUID patientId,
            @JsonProperty("nivel") String level,
            @JsonProperty("ocurridoEn") Instant occurredAt) {

        boolean isEscalation() {
            return "paciente_escalado".equals(type);
        }
    }
}
