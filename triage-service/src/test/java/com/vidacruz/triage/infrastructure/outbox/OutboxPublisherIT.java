package com.vidacruz.triage.infrastructure.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vidacruz.triage.PostgresTestConfig;
import com.vidacruz.triage.application.PatientService;
import com.vidacruz.triage.domain.IntakeData;
import com.vidacruz.triage.domain.PatientStatus;
import com.vidacruz.triage.domain.VitalSigns;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.common.errors.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.kafka.KafkaContainer;
import reactor.core.publisher.Mono;

@Import(PostgresTestConfig.class)
@SpringBootTest(properties = {
        "triage.outbox.batch-size=2",
        "spring.kafka.consumer.auto-offset-reset=earliest"})
class OutboxPublisherIT {

    @TestConfiguration(proxyBeanMethods = false)
    static class KafkaTestConfig {

        @Bean
        @ServiceConnection
        KafkaContainer kafkaContainer() {
            return new KafkaContainer("apache/kafka:3.9.2");
        }
    }

    @Autowired
    private OutboxPublisher publisher;

    @Autowired
    private PatientService patients;

    @Autowired
    private DatabaseClient database;

    @Autowired
    private ConsumerFactory<String, String> consumerFactory;

    @Autowired
    private ObjectMapper json;

    @MockitoSpyBean
    private KafkaTemplate<?, ?> kafkaTemplate;

    private KafkaTemplate<String, String> kafka;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        kafka = (KafkaTemplate<String, String>) kafkaTemplate;
        PostgresTestConfig.clearTables(database);
    }

    @Test
    void publishesPatientEventsInOrder() {
        var id = registerPatient();
        patients.changeStatus(id, PatientStatus.EN_CONSULTA).block();
        patients.changeStatus(id, PatientStatus.ALTA).block();

        publisher.publishPending().block();
        publisher.publishPending().block();

        assertThat(pending()).isZero();
        assertThat(messagesFor(id, 3))
                .extracting(message -> message.get("tipo").asText(), message -> message.get("versionPaciente").asInt())
                .containsExactly(
                        tuple("paciente_registrado", 1),
                        tuple("paciente_en_consulta", 2),
                        tuple("paciente_alta", 3));
    }

    @Test
    void keepsEventPendingWhenKafkaFails() {
        registerPatient();
        doReturn(CompletableFuture.failedFuture(new TimeoutException("no broker")))
                .when(kafka).send(anyString(), anyString(), anyString());

        publisher.publishPending().block();
        assertThat(pending()).isEqualTo(1);

        reset(kafka);
        publisher.publishPending().block();
        assertThat(pending()).isZero();
    }

    @Test
    void slowKafkaKeepsOneSendInFlightAndLimitsBatch() {
        registerPatient();
        registerPatient();
        registerPatient();
        var acknowledgement = new CompletableFuture<>();
        doReturn(acknowledgement).when(kafka).send(anyString(), anyString(), anyString());

        var cycle = publisher.publishPending().toFuture();
        verifySingleSend();

        acknowledgement.complete(null);
        cycle.join();
        verify(kafka, times(2)).send(anyString(), anyString(), anyString());
        assertThat(pending()).isEqualTo(1);
    }

    @Test
    void twoReplicasDoNotPublishTheSameEvent() {
        registerPatient();
        var acknowledgement = new CompletableFuture<>();
        doReturn(acknowledgement).when(kafka).send(anyString(), anyString(), anyString());

        var firstReplica = publisher.publishPending().toFuture();
        verifySingleSend();
        publisher.publishPending().block();
        acknowledgement.complete(null);
        firstReplica.join();

        verify(kafka, times(1)).send(anyString(), anyString(), anyString());
        assertThat(pending()).isZero();
    }

    private void verifySingleSend() {
        verify(kafka, timeout(10_000)).send(anyString(), anyString(), anyString());
        verify(kafka, after(300).times(1)).send(anyString(), anyString(), anyString());
    }

    private UUID registerPatient() {
        var vitalSigns = new VitalSigns(72, 120, 80, 98, new BigDecimal("36.5"), 2, 15);
        return patients.register(new IntakeData("Ana Ruiz", 54, vitalSigns, "Consulta general")).block().id();
    }

    private long pending() {
        return database.sql("SELECT count(*) FROM outbox WHERE published_at IS NULL")
                .mapValue(Long.class).one().block();
    }

    private List<JsonNode> messagesFor(UUID patientId, int expectedCount) {
        var messages = new ArrayList<JsonNode>();
        try (var consumer = consumerFactory.createConsumer("test-" + patientId, "")) {
            consumer.subscribe(List.of("triaje.eventos"));
            var deadline = Instant.now().plusSeconds(20);
            while (messages.size() < expectedCount && Instant.now().isBefore(deadline)) {
                for (var registration : consumer.poll(Duration.ofMillis(500))) {
                    if (registration.key().equals(patientId.toString())) {
                        messages.add(read(registration.value()));
                    }
                }
            }
        }
        return messages;
    }

    private JsonNode read(String message) {
        return Mono.fromCallable(() -> json.readTree(message)).block();
    }
}
