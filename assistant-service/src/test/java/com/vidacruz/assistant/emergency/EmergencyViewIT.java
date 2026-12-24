package com.vidacruz.assistant.emergency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

@Testcontainers(parallel = true)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class EmergencyViewIT {

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7.4.12-alpine").withExposedPorts(6379);

    @Container
    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.2");

    @Autowired
    private EmergencyView view;

    @Autowired
    private ReactiveStringRedisTemplate redis;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private KafkaListenerEndpointRegistry listeners;

    @Autowired
    private WebTestClient client;

    @BeforeAll
    static void createTopic() throws Exception {
        try (var admin = AdminClient.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic("triaje.eventos", 3, (short) 1))).all().get();
        }
    }

    @BeforeEach
    void setUp() {
        clearRedis();
        client = client.mutate().defaultHeader("X-API-Key", "test-only-api-key").build();
    }

    @Test
    void isReadyWhenRedisResponds() {
        client.get().uri("/actuator/health/readiness").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP");
    }

    @Test
    void countsActivePatientsPerLevel() {
        apply(UUID.randomUUID(), 1, TriageLevel.CRITICO, "REGISTRADO");
        apply(UUID.randomUUID(), 2, TriageLevel.CRITICO, "EN_CONSULTA");
        apply(UUID.randomUUID(), 2, TriageLevel.URGENTE, "ALTA");

        client.get().uri("/asistente/estado-urgencias").accept(MediaType.APPLICATION_JSON).exchange()
                .expectStatus().isOk()
                .expectBody().json("""
                        {"totalActivos": 2, "activosPorNivel": {
                            "CRITICO": 2, "URGENTE": 0, "URGENTE_2": 0, "NO_URGENTE": 0, "NO_URGENTE_2": 0}}
                        """);
    }

    @Test
    void reportsThatTheViewIsUnavailableWhenRedisStopsResponding() {
        assertThat(activeCritical()).isZero();
        var docker = REDIS.getDockerClient();
        docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try {
            client.mutate().responseTimeout(Duration.ofSeconds(15)).build()
                    .get().uri("/asistente/estado-urgencias").exchange()
                    .expectStatus().isEqualTo(503)
                    .expectBody().jsonPath("$.codigo").isEqualTo("DATOS_NO_DISPONIBLES");
        } finally {
            docker.unpauseContainerCmd(REDIS.getContainerId()).exec();
        }
    }

    @Test
    void ignoresRepeatedAndLateEvents() {
        var id = UUID.randomUUID();
        apply(id, 1, TriageLevel.CRITICO, "REGISTRADO");
        apply(id, 1, TriageLevel.CRITICO, "REGISTRADO");
        assertThat(activeCritical()).isEqualTo(1);

        apply(id, 3, TriageLevel.CRITICO, "ALTA");
        apply(id, 2, TriageLevel.CRITICO, "EN_CONSULTA");
        apply(id, 3, TriageLevel.CRITICO, "ALTA");
        assertThat(activeCritical()).isZero();
    }

    @Test
    void rebuildsTheViewFromKafkaWhenRedisLosesItsData() {
        for (int i = 0; i < 6; i++) {
            publish(UUID.randomUUID(), 1, "REGISTRADO");
        }
        var discharged = UUID.randomUUID();
        publish(discharged, 1, "REGISTRADO");
        kafka.send("triaje.eventos", discharged.toString(), "not json").join();
        publish(discharged, 2, "ALTA");
        var listener = listeners.getListenerContainer(TriageEventListener.LISTENER_ID);

        listener.start();
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(processedEverything()).isTrue());
        listener.stop();
        clearRedis();
        assertThat(activeCritical()).isZero();

        listener.start();
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(processedEverything()).isTrue());
        listener.stop();
    }

    private boolean processedEverything() {
        return activeCritical() == 6 && redis.keys("emergency:patient:*").count().block() == 7;
    }

    private void apply(UUID id, long version, TriageLevel level, String status) {
        view.apply(new PatientEvent(id, version, level, status), 0).block();
    }

    private void publish(UUID id, long version, String status) {
        kafka.send("triaje.eventos", id.toString(), """
                {"versionEsquema": 1, "tipo": "x", "pacienteId": "%s", "versionPaciente": %d,
                 "nivel": "CRITICO", "estado": "%s"}
                """.formatted(id, version, status)).join();
    }

    private long activeCritical() {
        return view.activePatients().block().get(TriageLevel.CRITICO);
    }

    private void clearRedis() {
        redis.execute(connection -> connection.serverCommands().flushAll()).blockLast();
    }
}
