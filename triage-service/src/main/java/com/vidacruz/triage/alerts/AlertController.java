package com.vidacruz.triage.alerts;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.Operation;
import java.time.Instant;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
class AlertController {

    private static final int MAX_RESULTS = 100;

    private final AlertRepository alerts;

    AlertController(AlertRepository alerts) {
        this.alerts = alerts;
    }

    @Operation(summary = "Ver las últimas alertas de pacientes escalados")
    @GetMapping("/triage/alertas")
    Flux<AlertResponse> latest() {
        return alerts.latest(MAX_RESULTS).map(AlertResponse::from);
    }

    record AlertResponse(
            @JsonProperty("pacienteId") UUID patientId,
            @JsonProperty("nivel") String level,
            @JsonProperty("escaladoEn") Instant escalatedAt,
            @JsonProperty("enviada") boolean sent,
            @JsonProperty("enviadaEn") Instant sentAt,
            @JsonProperty("intentos") int attempts) {

        static AlertResponse from(Alert alert) {
            return new AlertResponse(
                    alert.patientId(),
                    alert.level(),
                    alert.escalatedAt(),
                    alert.sentAt() != null,
                    alert.sentAt(),
                    alert.attempts());
        }
    }
}
