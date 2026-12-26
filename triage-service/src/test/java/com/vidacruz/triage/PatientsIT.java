package com.vidacruz.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;

import com.vidacruz.triage.application.ClinicalEventRepository;
import com.vidacruz.triage.application.PatientService;
import com.vidacruz.triage.domain.InvalidTransitionException;
import com.vidacruz.triage.domain.PatientStatus;
import io.r2dbc.spi.Connection;
import io.r2dbc.spi.ConnectionFactory;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@Import(PostgresTestConfig.class)
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {"spring.r2dbc.pool.initial-size=0",
                "spring.r2dbc.pool.max-size=2",
                "spring.r2dbc.pool.max-acquire-time=1s"})
class PatientsIT {

    private static final String CRITICAL_PATIENT = """
            {"nombreCompleto": "Ana Ruiz", "edad": 54, "frecuenciaCardiaca": 130, "presionSistolica": 180,
             "presionDiastolica": 110, "spo2": 97, "temperatura": 36.8, "dolor": 8, "gcs": 15,
             "quejaPrincipal": "Dolor torácico"}
            """;

    @Autowired
    private WebTestClient client;

    @Autowired
    private DatabaseClient database;

    @Autowired
    private PatientService patients;

    @Autowired
    private ConnectionFactory connections;

    @MockitoSpyBean
    private ClinicalEventRepository events;

    @BeforeEach
    void setUp() {
        PostgresTestConfig.clearTables(database);
        client = client.mutate().defaultHeader("X-API-Key", "test-only-api-key").build();
    }

    @Test
    void publishesItsDocumentationWithoutApiKey() {
        var anonymous = client.mutate()
                .defaultHeaders(headers -> headers.remove("X-API-Key"))
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(4 * 1024 * 1024))
                .build();
        anonymous.get().uri("/triage/docs").exchange()
                .expectStatus().isFound()
                .expectHeader().location("/triage/swagger-ui/index.html");
        anonymous.get().uri("/triage/swagger-ui/index.html").exchange()
                .expectStatus().isOk()
                .expectBody().consumeWith(file -> assertThat(file.getResponseBody()).isNotEmpty());
        anonymous.get().uri("/triage/swagger-ui/swagger-ui-bundle.js").exchange()
                .expectStatus().isOk()
                .expectBody().consumeWith(file -> assertThat(file.getResponseBody()).isNotEmpty());
        anonymous.get().uri("/triage/docs/openapi").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.paths['/triage/pacientes'].post").exists()
                .jsonPath("$.components.securitySchemes.apiKey.name").isEqualTo("X-API-Key");
    }

    @Test
    void isReadyWhenPostgresResponds() {
        client.get().uri("/actuator/health/readiness").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP");
    }

    @Test
    void storesPatientAuditAndPendingMessage() {
        register(CRITICAL_PATIENT)
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").isNotEmpty()
                .jsonPath("$.nivel").isEqualTo("CRITICO")
                .jsonPath("$.slaMinutos").isEqualTo(5)
                .jsonPath("$.estado").isEqualTo("REGISTRADO")
                .jsonPath("$.fechaRegistro").value(date -> assertThat((String) date).endsWith("Z"));

        assertThat(singleRow("""
                SELECT a.event_type, a.previous_status, a.new_status,
                       a.occurred_at = p.registered_at AS same_date,
                       p.sla_due_at - p.registered_at = interval '5 minutes' AS correct_sla
                FROM clinical_audit a JOIN patients p ON p.id = a.patient_id
                """))
                .containsEntry("event_type", "paciente_registrado")
                .containsEntry("previous_status", null)
                .containsEntry("new_status", "REGISTRADO")
                .containsEntry("same_date", true)
                .containsEntry("correct_sla", true);

        assertThat(singleRow("""
                SELECT o.payload ->> 'tipo' AS type, o.payload ->> 'nivel' AS level,
                       o.message_key = p.id::text AS correct_key, o.published_at,
                       o.payload::text LIKE '%Ana%' AS exposes_name
                FROM outbox o CROSS JOIN patients p
                """))
                .containsEntry("type", "paciente_registrado")
                .containsEntry("level", "CRITICO")
                .containsEntry("correct_key", true)
                .containsEntry("published_at", null)
                .containsEntry("exposes_name", false);
    }

    @Test
    void rollsBackPatientWhenEventFails() {
        doReturn(Mono.error(new IllegalStateException("simulated failure"))).when(events).save(any());

        register(CRITICAL_PATIENT).expectStatus().is5xxServerError();

        assertThat(singleRow("SELECT count(*) AS total FROM patients")).containsEntry("total", 0L);
    }

    @Test
    void databaseRejectsAuditDeletion() {
        register(CRITICAL_PATIENT).expectStatus().isCreated();

        database.sql("DELETE FROM clinical_audit").then()
                .as(StepVerifier::create)
                .verifyErrorSatisfies(error -> assertThat(error).hasMessageContaining("cannot be modified"));
    }

    @Test
    void followsClinicalFlowAndAuditsEveryChange() {
        var id = registerAndGetId();

        changeStatus(id, "EN_CONSULTA").expectStatus().isOk();
        changeStatus(id, "ALTA").expectStatus().isOk();

        client.get().uri("/triage/pacientes/{id}", id).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.nombreCompleto").isEqualTo("Ana Ruiz")
                .jsonPath("$.signosVitales.frecuenciaCardiaca").isEqualTo(130)
                .jsonPath("$.estado").isEqualTo("ALTA")
                .jsonPath("$.escalado").isEqualTo(false)
                .jsonPath("$.segundosEnEstado").isNumber();
        assertThat(database.sql("""
                        SELECT concat_ws(' ', a.event_type, a.previous_status, a.new_status,
                                         o.payload ->> 'versionPaciente')
                        FROM clinical_audit a JOIN outbox o USING (event_id) ORDER BY a.id
                        """).mapValue(String.class).all().collectList().block())
                .containsExactly(
                        "paciente_registrado REGISTRADO 1",
                        "paciente_en_consulta REGISTRADO EN_CONSULTA 2",
                        "paciente_alta EN_CONSULTA ALTA 3");
    }

    @Test
    void invalidTransitionReturnsConflictWithoutTrace() {
        var id = registerAndGetId();
        changeStatus(id, "ALTA").expectStatus().isOk();

        changeStatus(id, "EN_CONSULTA").expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.detail").isEqualTo("Un paciente en estado ALTA no puede pasar a EN_CONSULTA");

        assertThat(singleRow("SELECT count(*) AS total FROM clinical_audit")).containsEntry("total", 2L);
    }

    @Test
    void concurrentChangesAreAppliedOnce() {
        var id = UUID.fromString(registerAndGetId());
        var change = patients.changeStatus(id, PatientStatus.EN_CONSULTA)
                .map(patient -> "applied")
                .onErrorReturn(InvalidTransitionException.class, "rejected");

        assertThat(Flux.merge(change, change).collectList().block())
                .containsExactlyInAnyOrder("applied", "rejected");
    }

    @Test
    void returnsNotFoundForUnknownPatient() {
        client.get().uri("/triage/pacientes/{id}", UUID.randomUUID()).exchange().expectStatus().isNotFound();
        changeStatus(UUID.randomUUID().toString(), "ALTA").expectStatus().isNotFound();
    }

    @Test
    void returnsUnavailableWhenPoolIsExhausted() {
        var busy = Flux.range(0, 2).concatMap(i -> connections.create()).collectList().block();
        try {
            register(CRITICAL_PATIENT).expectStatus().isEqualTo(503);
        } finally {
            Flux.fromIterable(busy).concatMap(Connection::close).blockLast();
        }
        register(CRITICAL_PATIENT).expectStatus().isCreated();
    }

    private String registerAndGetId() {
        register(CRITICAL_PATIENT).expectStatus().isCreated();
        return singleRow("SELECT id FROM patients").get("id").toString();
    }

    private WebTestClient.ResponseSpec changeStatus(String id, String status) {
        return client.patch().uri("/triage/pacientes/{id}/estado", id)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("estado", status))
                .exchange();
    }

    private WebTestClient.ResponseSpec register(String body) {
        return client.post().uri("/triage/pacientes")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange();
    }

    private Map<String, Object> singleRow(String sql) {
        return database.sql(sql).fetch().one().block();
    }
}
