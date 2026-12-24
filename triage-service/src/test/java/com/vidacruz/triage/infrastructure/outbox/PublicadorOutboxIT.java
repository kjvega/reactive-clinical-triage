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
import com.vidacruz.triage.PostgresDePruebas;
import com.vidacruz.triage.application.PacienteService;
import com.vidacruz.triage.domain.DatosIngreso;
import com.vidacruz.triage.domain.EstadoPaciente;
import com.vidacruz.triage.domain.SignosVitales;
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

@Import(PostgresDePruebas.class)
@SpringBootTest(properties = {
        "triage.outbox.tamano-lote=2",
        "spring.kafka.consumer.auto-offset-reset=earliest"})
class PublicadorOutboxIT {

    @TestConfiguration(proxyBeanMethods = false)
    static class KafkaDePruebas {

        @Bean
        @ServiceConnection
        KafkaContainer kafkaContainer() {
            return new KafkaContainer("apache/kafka:3.9.2");
        }
    }

    @Autowired
    private PublicadorOutbox publicador;

    @Autowired
    private PacienteService pacientes;

    @Autowired
    private DatabaseClient baseDatos;

    @Autowired
    private ConsumerFactory<String, String> consumidores;

    @Autowired
    private ObjectMapper json;

    @MockitoSpyBean
    private KafkaTemplate<?, ?> plantillaKafka;

    private KafkaTemplate<String, String> kafka;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void prepararPrueba() {
        kafka = (KafkaTemplate<String, String>) plantillaKafka;
        PostgresDePruebas.vaciarTablas(baseDatos);
    }

    @Test
    void publicaLosEventosDeUnPacienteEnOrden() {
        var id = registrarPaciente();
        pacientes.cambiarEstado(id, EstadoPaciente.EN_CONSULTA).block();
        pacientes.cambiarEstado(id, EstadoPaciente.ALTA).block();

        publicador.publicarPendientes().block();
        publicador.publicarPendientes().block();

        assertThat(pendientes()).isZero();
        assertThat(mensajesDe(id, 3))
                .extracting(mensaje -> mensaje.get("tipo").asText(), mensaje -> mensaje.get("versionPaciente").asInt())
                .containsExactly(
                        tuple("paciente_registrado", 1),
                        tuple("paciente_en_consulta", 2),
                        tuple("paciente_alta", 3));
    }

    @Test
    void siKafkaFallaElEventoSigueEsperando() {
        registrarPaciente();
        doReturn(CompletableFuture.failedFuture(new TimeoutException("sin broker")))
                .when(kafka).send(anyString(), anyString(), anyString());

        publicador.publicarPendientes().block();
        assertThat(pendientes()).isEqualTo(1);

        reset(kafka);
        publicador.publicarPendientes().block();
        assertThat(pendientes()).isZero();
    }

    @Test
    void conKafkaLentoSoloHayUnEnvioEnCursoYElLoteEsLimitado() {
        registrarPaciente();
        registrarPaciente();
        registrarPaciente();
        var confirmacion = new CompletableFuture<>();
        doReturn(confirmacion).when(kafka).send(anyString(), anyString(), anyString());

        var ciclo = publicador.publicarPendientes().toFuture();
        comprobarQueSoloHayUnEnvio();

        confirmacion.complete(null);
        ciclo.join();
        verify(kafka, times(2)).send(anyString(), anyString(), anyString());
        assertThat(pendientes()).isEqualTo(1);
    }

    @Test
    void dosReplicasNoPublicanElMismoEvento() {
        registrarPaciente();
        var confirmacion = new CompletableFuture<>();
        doReturn(confirmacion).when(kafka).send(anyString(), anyString(), anyString());

        var primeraReplica = publicador.publicarPendientes().toFuture();
        comprobarQueSoloHayUnEnvio();
        publicador.publicarPendientes().block();
        confirmacion.complete(null);
        primeraReplica.join();

        verify(kafka, times(1)).send(anyString(), anyString(), anyString());
        assertThat(pendientes()).isZero();
    }

    private void comprobarQueSoloHayUnEnvio() {
        verify(kafka, timeout(10_000)).send(anyString(), anyString(), anyString());
        verify(kafka, after(300).times(1)).send(anyString(), anyString(), anyString());
    }

    private UUID registrarPaciente() {
        var signos = new SignosVitales(72, 120, 80, 98, new BigDecimal("36.5"), 2, 15);
        return pacientes.registrar(new DatosIngreso("Ana Ruiz", 54, signos, "Consulta general")).block().id();
    }

    private long pendientes() {
        return baseDatos.sql("SELECT count(*) FROM outbox WHERE publicado_en IS NULL")
                .mapValue(Long.class).one().block();
    }

    private List<JsonNode> mensajesDe(UUID pacienteId, int esperados) {
        var mensajes = new ArrayList<JsonNode>();
        try (var consumidor = consumidores.createConsumer("prueba-" + pacienteId, "")) {
            consumidor.subscribe(List.of("triaje.eventos"));
            var limite = Instant.now().plusSeconds(20);
            while (mensajes.size() < esperados && Instant.now().isBefore(limite)) {
                for (var registro : consumidor.poll(Duration.ofMillis(500))) {
                    if (registro.key().equals(pacienteId.toString())) {
                        mensajes.add(leer(registro.value()));
                    }
                }
            }
        }
        return mensajes;
    }

    private JsonNode leer(String mensaje) {
        return Mono.fromCallable(() -> json.readTree(mensaje)).block();
    }
}
