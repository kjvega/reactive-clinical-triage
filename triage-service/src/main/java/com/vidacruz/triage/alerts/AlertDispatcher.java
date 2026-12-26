package com.vidacruz.triage.alerts;

import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/** Envía las alertas a un webhook que acepta el formato {@code {"text": "..."}} de Slack. */
@Component
class AlertDispatcher {

    private static final Logger log = LoggerFactory.getLogger(AlertDispatcher.class);

    private static final int BATCH_SIZE = 10;
    private static final int MAX_CONCURRENT_SENDS = 4;
    private static final Duration SEND_TIMEOUT = Duration.ofSeconds(5);

    private final AlertRepository alerts;
    private final WebClient webhook;
    private final String webhookUrl;

    AlertDispatcher(
            AlertRepository alerts, WebClient.Builder webClient, @Value("${triage.alerts.webhook-url}") String webhookUrl) {
        this.alerts = alerts;
        this.webhook = webClient.build();
        this.webhookUrl = webhookUrl;
        if (webhookUrl.isBlank()) {
            log.warn("No alert webhook is configured: alerts will be stored but not sent");
        }
    }

    @Scheduled(fixedDelayString = "${triage.alerts.interval}")
    Mono<Void> sendPending() {
        if (webhookUrl.isBlank()) {
            return Mono.empty();
        }
        return alerts.claimDue(BATCH_SIZE)
                .flatMapIterable(due -> due)
                .flatMap(this::send, MAX_CONCURRENT_SENDS)
                .then()
                .onErrorResume(error -> {
                    log.error("Could not process pending alerts; retrying in the next cycle", error);
                    return Mono.empty();
                });
    }

    private Mono<Void> send(Alert alert) {
        return webhook.post().uri(webhookUrl)
                .bodyValue(Map.of("text", describe(alert)))
                .retrieve()
                .toBodilessEntity()
                .timeout(SEND_TIMEOUT)
                .then(Mono.defer(() -> alerts.markSent(alert.patientId())))
                .onErrorResume(error -> {
                    // El mensaje de error puede contener la URL del webhook, que es secreta.
                    log.warn("Alert for patient {} failed on attempt {} ({}); it will be retried",
                            alert.patientId(), alert.attempts(), error.getClass().getSimpleName());
                    return Mono.empty();
                });
    }

    private String describe(Alert alert) {
        return "Paciente escalado: nivel %s. Superó su tiempo máximo de espera sin entrar a consulta. Id: %s. Hora: %s"
                .formatted(alert.level(), alert.patientId(), alert.escalatedAt());
    }
}
