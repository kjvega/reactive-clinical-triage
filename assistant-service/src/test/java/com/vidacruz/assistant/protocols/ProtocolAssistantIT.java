package com.vidacruz.assistant.protocols;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.test.web.reactive.server.WebTestClient.ResponseSpec;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.init-sqls=CREATE EXTENSION IF NOT EXISTS vector",
        "assistant.gemini.timeout=1s"})
class ProtocolAssistantIT {

    private static final FakeGemini GEMINI = new FakeGemini();

    private static final String MAIN_MODEL = "gemini-3.5-flash-lite";
    private static final String FALLBACK_MODEL = "gemini-3.1-flash-lite";
    private static final String EMBEDDING_MODEL = "gemini-embedding-001";
    private static final String SEPSIS_QUESTION = "¿Cuándo se administra el primer antibiótico en sepsis?";
    private static final String SEPSIS_ANSWER = """
            {"supported": true, "claims": [{"text": "Se administra en la primera hora.", "source": "%s",
             "quote": "Antibiótico de amplio espectro en la primera hora"}]}
            """;
    private static final String INVENTED_ANSWER = """
            {"supported": true, "claims": [{"text": "Dar vancomicina.", "source": "F1", "quote": "Vancomicina 1 g"}]}
            """;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg17").asCompatibleSubstituteFor("postgres"));

    @Autowired
    private ProtocolIndexer indexer;

    @Autowired
    private DatabaseClient database;

    @Autowired
    private CircuitBreakerRegistry breakers;

    @Autowired
    private BulkheadRegistry bulkheads;

    @Autowired
    private MeterRegistry metrics;

    @Autowired
    private WebTestClient client;

    @DynamicPropertySource
    static void geminiUrl(DynamicPropertyRegistry registry) {
        registry.add("assistant.gemini.base-url", GEMINI::url);
    }

    @BeforeEach
    void setUp() {
        GEMINI.reset();
        breakers.getAllCircuitBreakers().forEach(breaker -> breaker.reset());
        indexer.indexPending().block();
        client = client.mutate()
                .defaultHeader("X-API-Key", "test-only-api-key")
                .responseTimeout(Duration.ofSeconds(15))
                .build();
    }

    @Test
    void answersAboutHypertensiveCrisisCitingItsProtocol() {
        GEMINI.answersWith("""
                {"supported": true, "claims": [{"text": "Reconfirmar la presión tras 5 minutos de reposo.",
                 "source": "%s", "quote": "Reconfirmar la presión tras 5 minutos de reposo"}]}
                """.formatted(labelOf("Medidas iniciales", "¿Cuáles son las medidas iniciales ante una crisis hipertensiva?")));

        ask("¿Cuáles son las medidas iniciales ante una crisis hipertensiva?")
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.respuesta").isEqualTo(
                        "Reconfirmar la presión tras 5 minutos de reposo. [PROTO-001, Medidas iniciales]")
                .jsonPath("$.fuentes.length()").isEqualTo(1)
                .jsonPath("$.fuentes[0].protocolo").isEqualTo("PROTO-001")
                .jsonPath("$.fuentes[0].seccion").isEqualTo("Medidas iniciales");
    }

    @Test
    void answersAboutTheFirstAntibioticInSepsisCitingItsProtocol() {
        GEMINI.answersWith(SEPSIS_ANSWER.formatted(labelOf("Acciones iniciales", SEPSIS_QUESTION)));

        ask(SEPSIS_QUESTION)
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.fuentes[0].protocolo").isEqualTo("PROTO-002")
                .jsonPath("$.fuentes[0].seccion").isEqualTo("Acciones iniciales");
    }

    @Test
    void saysThereIsNoProtocolWithoutAskingTheModel() {
        assertNoProtocol(ask("¿Cuál es el tratamiento de primera línea para la diabetes tipo 2?"));

        assertThat(GEMINI.chatRequests()).isEmpty();
    }

    @Test
    void saysThereIsNoProtocolWhenTheModelFindsNoSupport() {
        GEMINI.answersWith("{\"supported\": false, \"claims\": []}");

        assertNoProtocol(ask("¿Qué secuelas deja la sepsis a los diez años?"));
    }

    @Test
    void asksAgainWhenTheFirstAnswerCannotBeVerified() {
        var label = labelOf("Acciones iniciales", SEPSIS_QUESTION);
        GEMINI.answersWith(INVENTED_ANSWER, SEPSIS_ANSWER.formatted(label));

        ask(SEPSIS_QUESTION).expectStatus().isOk();
        assertThat(GEMINI.chatRequests()).hasSize(2);
    }

    @Test
    void neverReturnsAnAnswerThatCannotBeVerified() {
        GEMINI.answersWith(INVENTED_ANSWER);

        var body = assertUnavailable(ask(SEPSIS_QUESTION), "RESPUESTA_NO_VERIFICABLE");

        assertThat(body).doesNotContainIgnoringCase("vancomicina");
        assertThat(GEMINI.chatRequests()).hasSize(2);
    }

    @Test
    void sendsOnlyTheRetrievedProtocolAndAsksForStructuredOutput() {
        GEMINI.answersWith("{\"supported\": false, \"claims\": []}");
        ask(SEPSIS_QUESTION).expectStatus().isOk();

        var request = GEMINI.chatRequests().getFirst().toString();

        assertThat(request).contains("Lactato y hemocultivos", SEPSIS_QUESTION, "application/json", "supported");
        assertThat(request).doesNotContain("Nifedipino");
    }

    @Test
    void opensTheCircuitWhenGeminiKeepsFailing() {
        GEMINI.failsWith(500);
        for (int i = 0; i < 5; i++) {
            assertUnavailable(ask(SEPSIS_QUESTION), "LLM_NO_DISPONIBLE");
        }

        GEMINI.reset();
        assertUnavailable(ask(SEPSIS_QUESTION), "LLM_NO_DISPONIBLE");
        assertThat(breakers.circuitBreaker("gemini-embeddings").getMetrics().getNumberOfNotPermittedCalls()).isEqualTo(1);
    }

    @Test
    void repeatsTheCallWhenGeminiFailsOnce() {
        answersSepsisQuestion();
        GEMINI.failsWith(503, MAIN_MODEL, 1);

        ask(SEPSIS_QUESTION).expectStatus().isOk();

        assertThat(GEMINI.chatModels()).containsExactly(MAIN_MODEL, MAIN_MODEL);
        assertThat(breakers.circuitBreaker("gemini-chat").getMetrics().getNumberOfFailedCalls()).isZero();
    }

    @Test
    void repeatsTheSearchWhenGeminiFailsOnce() {
        answersSepsisQuestion();
        GEMINI.failsWith(503, EMBEDDING_MODEL, 1);

        ask(SEPSIS_QUESTION).expectStatus().isOk();
    }

    @Test
    void asksTheFallbackModelWhenTheMainOneIsDown() {
        answersSepsisQuestion();
        GEMINI.failsWith(503, MAIN_MODEL, Integer.MAX_VALUE);

        ask(SEPSIS_QUESTION).expectStatus().isOk()
                .expectBody().jsonPath("$.fuentes[0].protocolo").isEqualTo("PROTO-002");

        assertThat(GEMINI.chatModels()).containsExactly(MAIN_MODEL, MAIN_MODEL, FALLBACK_MODEL);
    }

    @Test
    void doesNotRepeatACallOverTheQuota() {
        answersSepsisQuestion();
        GEMINI.failsWith(429, MAIN_MODEL, Integer.MAX_VALUE);

        ask(SEPSIS_QUESTION).expectStatus().isOk();

        assertThat(GEMINI.chatModels()).containsExactly(MAIN_MODEL, FALLBACK_MODEL);
    }

    @Test
    void isUnavailableWhenBothModelsAreDown() {
        GEMINI.failsWith(503, "flash-lite", Integer.MAX_VALUE);

        assertUnavailable(ask(SEPSIS_QUESTION), "LLM_NO_DISPONIBLE");

        assertThat(GEMINI.chatModels()).containsExactly(MAIN_MODEL, MAIN_MODEL, FALLBACK_MODEL, FALLBACK_MODEL);
    }

    @Test
    void stopsWaitingWhenGeminiIsTooSlow() {
        GEMINI.answersWith("{\"supported\": false, \"claims\": []}");
        GEMINI.takes(Duration.ofSeconds(10));

        var start = System.nanoTime();
        assertUnavailable(ask(SEPSIS_QUESTION), "LLM_NO_DISPONIBLE");

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
    }

    @Test
    void rejectsExcessCallsWithoutOpeningTheCircuit() {
        var bulkhead = bulkheads.bulkhead("gemini");
        var permits = bulkhead.getMetrics().getAvailableConcurrentCalls();
        for (int i = 0; i < permits; i++) {
            bulkhead.acquirePermission();
        }
        try {
            assertUnavailable(ask(SEPSIS_QUESTION), "LLM_NO_DISPONIBLE");
            assertThat(breakers.circuitBreaker("gemini-embeddings").getMetrics().getNumberOfFailedCalls()).isZero();
        } finally {
            for (int i = 0; i < permits; i++) {
                bulkhead.onComplete();
            }
        }
    }

    @Test
    void doesNotClaimThatAProtocolIsMissingBeforeIndexingThemAll() {
        database.sql("DELETE FROM protocol_sections WHERE protocol = 'PROTO-002'").then().block();
        ReflectionTestUtils.setField(indexer, "complete", false);
        GEMINI.failsWith(500);
        indexer.indexPending().block();
        assertUnavailable(ask(SEPSIS_QUESTION), "LLM_NO_DISPONIBLE");

        GEMINI.reset();
        indexer.indexPending().block();
        assertThat(countSections()).isEqualTo(7);
        assertThat(indexer.isComplete()).isTrue();
    }

    @Test
    void stopsIndexingWhenTheSchedulerRepeatsACompleteCycle() {
        ReflectionTestUtils.setField(indexer, "complete", false);
        var cycle = indexer.indexPending();
        cycle.block();
        database.sql("DELETE FROM protocol_sections WHERE protocol = 'PROTO-003'").then().block();

        cycle.block();

        assertThat(countSections()).as("does not look for missing sections again").isEqualTo(5);
        ReflectionTestUtils.setField(indexer, "complete", false);
        indexer.indexPending().block();
        assertThat(countSections()).isEqualTo(7);
    }

    @Test
    void measuresTheLatencyOfTheModel() {
        GEMINI.answersWith("{\"supported\": false, \"claims\": []}");
        ask(SEPSIS_QUESTION).expectStatus().isOk().expectHeader().exists("X-Correlation-Id");

        assertThat(metrics.get("assistant.llm.latency")
                .tags("operation", "gemini-chat", "outcome", "success").timer().count()).isPositive();
    }

    @Test
    void rejectsInvalidQuestions() {
        ask(" ").expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errores[0].campo").isEqualTo("pregunta");
        ask("a".repeat(501)).expectStatus().isBadRequest();
    }

    private void answersSepsisQuestion() {
        GEMINI.answersWith(SEPSIS_ANSWER.formatted(labelOf("Acciones iniciales", SEPSIS_QUESTION)));
    }

    private long countSections() {
        return database.sql("SELECT count(*) FROM protocol_sections").mapValue(Long.class).one().block();
    }

    private ResponseSpec ask(String question) {
        return client.post().uri("/asistente/consulta").bodyValue(Map.of("pregunta", question)).exchange();
    }

    private void assertNoProtocol(ResponseSpec response) {
        response.expectStatus().isOk().expectBody().json("""
                {"respuesta": "No existe un protocolo disponible para responder a esta pregunta.", "fuentes": []}
                """);
    }

    private String assertUnavailable(ResponseSpec response, String code) {
        var body = response.expectStatus().isEqualTo(503)
                .expectHeader().exists("Retry-After")
                .expectBody(String.class).returnResult().getResponseBody();
        assertThat(body).contains("\"codigo\":\"" + code + "\"");
        return body;
    }

    /**
     * Pregunta una vez para ver qué etiqueta da el servidor a la sección, porque las similitudes iguales no tienen
     * un orden fijo.
     */
    private String labelOf(String section, String question) {
        GEMINI.answersWith("{\"supported\": false, \"claims\": []}");
        ask(question).expectStatus().isOk();
        var message = GEMINI.chatRequests().getFirst().at("/contents/0/parts/0/text").asText();
        GEMINI.reset();
        return message.lines()
                .filter(line -> line.contains(section + ":"))
                .map(line -> line.substring(1, line.indexOf(']')))
                .findFirst().orElseThrow();
    }
}
