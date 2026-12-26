package com.vidacruz.triage.alerts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.sun.net.httpserver.HttpServer;
import com.vidacruz.triage.KafkaTestConfig;
import com.vidacruz.triage.PostgresTestConfig;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

@Import({PostgresTestConfig.class, KafkaTestConfig.class})
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "spring.kafka.listener.auto-startup=true")
class AlertsIT {

    private static final List<String> RECEIVED = new CopyOnWriteArrayList<>();
    private static final AtomicInteger WEBHOOK_STATUS = new AtomicInteger();
    private static final HttpServer WEBHOOK = startWebhook();

    @Autowired
    private AlertDispatcher dispatcher;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private KafkaAdmin kafkaAdmin;

    @Autowired
    private DatabaseClient database;

    @Autowired
    private WebTestClient client;

    @DynamicPropertySource
    static void webhookUrl(DynamicPropertyRegistry registry) {
        registry.add("triage.alerts.webhook-url", () -> "http://localhost:" + WEBHOOK.getAddress().getPort());
    }

    @AfterAll
    static void stopWebhook() {
        WEBHOOK.stop(0);
    }

    @BeforeEach
    void setUp() {
        kafkaAdmin.initialize();
        database.sql("TRUNCATE alerts").then().block();
        RECEIVED.clear();
        WEBHOOK_STATUS.set(200);
        client = client.mutate().defaultHeader("X-API-Key", "test-only-api-key").build();
    }

    @Test
    void repeatedEscalationEventsSendASingleAlert() {
        var id = UUID.randomUUID();
        publish(id, "paciente_escalado");
        publish(id, "paciente_escalado");
        awaitAlertAndDrain(id);

        dispatcher.sendPending().block();
        dispatcher.sendPending().block();

        assertThat(RECEIVED).singleElement().asString().contains("\"text\"", "CRITICO", id.toString());
        client.get().uri("/triage/alertas").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].pacienteId").isEqualTo(id.toString())
                .jsonPath("$[0].enviada").isEqualTo(true);
    }

    @Test
    void retriesLaterWhenTheWebhookFails() {
        var id = UUID.randomUUID();
        publish(id, "paciente_escalado");
        awaitAlertAndDrain(id);

        WEBHOOK_STATUS.set(500);
        dispatcher.sendPending().block();
        dispatcher.sendPending().block();
        assertThat(RECEIVED).as("waits before retrying").hasSize(1);

        WEBHOOK_STATUS.set(200);
        database.sql("UPDATE alerts SET next_attempt_at = now()").then().block();
        dispatcher.sendPending().block();
        assertThat(RECEIVED).hasSize(2);
        assertThat(sentAlerts()).isEqualTo(1);
    }

    /** Espera un evento marcador posterior, para que todos los anteriores ya se hayan procesado. */
    private void awaitAlertAndDrain(UUID id) {
        kafka.send("triaje.eventos", id.toString(), "not json").join();
        publish(id, "paciente_alta");
        var marker = UUID.randomUUID();
        kafka.send("triaje.eventos", id.toString(), event(marker, "paciente_escalado")).join();
        await().atMost(Duration.ofSeconds(30)).until(() -> database
                .sql("DELETE FROM alerts WHERE patient_id = :id").bind("id", marker).fetch().rowsUpdated().block() == 1);
    }

    private void publish(UUID id, String type) {
        kafka.send("triaje.eventos", id.toString(), event(id, type)).join();
    }

    private String event(UUID id, String type) {
        return """
                {"tipo": "%s", "pacienteId": "%s", "nivel": "CRITICO", "estado": "REGISTRADO",
                 "versionPaciente": 2, "ocurridoEn": "2026-12-24T10:00:00Z"}
                """.formatted(type, id);
    }

    private long sentAlerts() {
        return database.sql("SELECT count(*) FROM alerts WHERE sent_at IS NOT NULL").mapValue(Long.class).one().block();
    }

    private static HttpServer startWebhook() {
        try {
            var server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                RECEIVED.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                exchange.sendResponseHeaders(WEBHOOK_STATUS.get(), -1);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
    }
}
