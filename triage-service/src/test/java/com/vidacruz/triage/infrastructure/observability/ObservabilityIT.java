package com.vidacruz.triage.infrastructure.observability;

import static org.assertj.core.api.Assertions.assertThat;

import com.vidacruz.triage.PostgresTestConfig;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.test.web.reactive.server.WebTestClient.ResponseSpec;

@Import(PostgresTestConfig.class)
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class ObservabilityIT {

    @Autowired
    private WebTestClient client;

    @Autowired
    private DatabaseClient database;

    @Autowired
    private MeterRegistry metrics;

    @BeforeEach
    void setUp() {
        PostgresTestConfig.clearTables(database);
        client = client.mutate().defaultHeader("X-API-Key", "test-only-api-key").build();
    }

    @Test
    void theCorrelationIdReachesTheResponseTheLogsAndTheEvent(CapturedOutput output) {
        register("request-42", 130).expectStatus().isCreated()
                .expectHeader().valueEquals("X-Correlation-Id", "request-42");

        assertThat(output).contains("\"correlationId\":\"request-42\"");
        assertThat(database.sql("SELECT correlation_id FROM outbox").mapValue(String.class).one().block())
                .isEqualTo("request-42");
    }

    @Test
    void replacesAnUnsafeCorrelationId() {
        register("<script>", 130).expectHeader().valueMatches("X-Correlation-Id", "[0-9a-f-]{36}");
    }

    @Test
    void rejectedRequestsAlsoHaveACorrelationId() {
        client.mutate().defaultHeaders(headers -> headers.remove("X-API-Key")).build()
                .get().uri("/triage/alertas").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().exists("X-Correlation-Id");
    }

    @Test
    void countsOnlyRegisteredPatientsByLevel() {
        var critical = metrics.get("triage.patients.classified").tag("level", "CRITICO").counter();
        var before = critical.count();

        register("a", 130).expectStatus().isCreated();
        register("b", 999).expectStatus().isBadRequest();

        assertThat(critical.count() - before).isEqualTo(1);
    }

    private ResponseSpec register(String correlationId, int heartRate) {
        return client.post().uri("/triage/pacientes")
                .header("X-Correlation-Id", correlationId)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"nombreCompleto": "Ana Ruiz", "edad": 54, "frecuenciaCardiaca": %d, "presionSistolica": 120,
                         "presionDiastolica": 80, "spo2": 97, "temperatura": 36.8, "dolor": 2, "gcs": 15,
                         "quejaPrincipal": "Consulta"}
                        """.formatted(heartRate))
                .exchange();
    }
}
