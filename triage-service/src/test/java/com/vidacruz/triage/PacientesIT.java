package com.vidacruz.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;

import com.vidacruz.triage.application.EventoClinicoRepository;
import com.vidacruz.triage.application.PacienteService;
import com.vidacruz.triage.domain.EstadoPaciente;
import com.vidacruz.triage.domain.TransicionInvalidaException;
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

@Import(PostgresDePruebas.class)
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {"spring.r2dbc.pool.initial-size=0",
                "spring.r2dbc.pool.max-size=2",
                "spring.r2dbc.pool.max-acquire-time=1s"})
class PacientesIT {

    private static final String PACIENTE_CRITICO = """
            {"nombreCompleto": "Ana Ruiz", "edad": 54, "frecuenciaCardiaca": 130, "presionSistolica": 180,
             "presionDiastolica": 110, "spo2": 97, "temperatura": 36.8, "dolor": 8, "gcs": 15,
             "quejaPrincipal": "Dolor torácico"}
            """;

    @Autowired
    private WebTestClient cliente;

    @Autowired
    private DatabaseClient baseDatos;

    @Autowired
    private PacienteService pacientes;

    @Autowired
    private ConnectionFactory conexiones;

    @MockitoSpyBean
    private EventoClinicoRepository eventos;

    @BeforeEach
    void prepararPrueba() {
        PostgresDePruebas.vaciarTablas(baseDatos);
        cliente = cliente.mutate().defaultHeader("X-API-Key", "clave-solo-para-pruebas").build();
    }

    @Test
    void estaListoCuandoPostgresResponde() {
        cliente.get().uri("/actuator/health/readiness").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP");
    }

    @Test
    void guardaPacienteAuditoriaYMensajePendiente() {
        registrar(PACIENTE_CRITICO)
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").isNotEmpty()
                .jsonPath("$.nivel").isEqualTo("CRITICO")
                .jsonPath("$.slaMinutos").isEqualTo(5)
                .jsonPath("$.estado").isEqualTo("REGISTRADO")
                .jsonPath("$.fechaRegistro").value(fecha -> assertThat((String) fecha).endsWith("Z"));

        assertThat(unicaFila("""
                SELECT a.tipo_evento, a.estado_anterior, a.estado_nuevo,
                       a.ocurrido_en = p.fecha_registro AS misma_fecha,
                       p.sla_vence_en - p.fecha_registro = interval '5 minutes' AS sla_correcto
                FROM auditoria_clinica a JOIN pacientes p ON p.id = a.paciente_id
                """))
                .containsEntry("tipo_evento", "paciente_registrado")
                .containsEntry("estado_anterior", null)
                .containsEntry("estado_nuevo", "REGISTRADO")
                .containsEntry("misma_fecha", true)
                .containsEntry("sla_correcto", true);

        assertThat(unicaFila("""
                SELECT o.mensaje ->> 'tipo' AS tipo, o.mensaje ->> 'nivel' AS nivel,
                       o.clave = p.id::text AS clave_correcta, o.publicado_en,
                       o.mensaje::text LIKE '%Ana%' AS expone_nombre
                FROM outbox o CROSS JOIN pacientes p
                """))
                .containsEntry("tipo", "paciente_registrado")
                .containsEntry("nivel", "CRITICO")
                .containsEntry("clave_correcta", true)
                .containsEntry("publicado_en", null)
                .containsEntry("expone_nombre", false);
    }

    @Test
    void noGuardaElPacienteSiFallaElEvento() {
        doReturn(Mono.error(new IllegalStateException("fallo simulado"))).when(eventos).guardar(any());

        registrar(PACIENTE_CRITICO).expectStatus().is5xxServerError();

        assertThat(unicaFila("SELECT count(*) AS total FROM pacientes")).containsEntry("total", 0L);
    }

    @Test
    void laBaseDeDatosImpideBorrarLaAuditoria() {
        registrar(PACIENTE_CRITICO).expectStatus().isCreated();

        baseDatos.sql("DELETE FROM auditoria_clinica").then()
                .as(StepVerifier::create)
                .verifyErrorSatisfies(error -> assertThat(error).hasMessageContaining("no se puede modificar"));
    }

    @Test
    void recorreElFlujoClinicoYAuditaCadaCambio() {
        var id = idDeNuevoPaciente();

        cambiarEstado(id, "EN_CONSULTA").expectStatus().isOk();
        cambiarEstado(id, "ALTA").expectStatus().isOk();

        cliente.get().uri("/triage/pacientes/{id}", id).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.nombreCompleto").isEqualTo("Ana Ruiz")
                .jsonPath("$.signosVitales.frecuenciaCardiaca").isEqualTo(130)
                .jsonPath("$.estado").isEqualTo("ALTA")
                .jsonPath("$.escalado").isEqualTo(false)
                .jsonPath("$.segundosEnEstado").isNumber();
        assertThat(baseDatos.sql("""
                        SELECT concat_ws(' ', a.tipo_evento, a.estado_anterior, a.estado_nuevo,
                                         o.mensaje ->> 'versionPaciente')
                        FROM auditoria_clinica a JOIN outbox o USING (evento_id) ORDER BY a.id
                        """).mapValue(String.class).all().collectList().block())
                .containsExactly(
                        "paciente_registrado REGISTRADO 1",
                        "paciente_en_consulta REGISTRADO EN_CONSULTA 2",
                        "paciente_alta EN_CONSULTA ALTA 3");
    }

    @Test
    void unaTransicionInvalidaDevuelveConflictoYNoDejaRastro() {
        var id = idDeNuevoPaciente();
        cambiarEstado(id, "ALTA").expectStatus().isOk();

        cambiarEstado(id, "EN_CONSULTA").expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.detail").isEqualTo("Un paciente en estado ALTA no puede pasar a EN_CONSULTA");

        assertThat(unicaFila("SELECT count(*) AS total FROM auditoria_clinica")).containsEntry("total", 2L);
    }

    @Test
    void dosCambiosSimultaneosNoSeAplicanDosVeces() {
        var id = UUID.fromString(idDeNuevoPaciente());
        var cambio = pacientes.cambiarEstado(id, EstadoPaciente.EN_CONSULTA)
                .map(paciente -> "aplicado")
                .onErrorReturn(TransicionInvalidaException.class, "rechazado");

        assertThat(Flux.merge(cambio, cambio).collectList().block())
                .containsExactlyInAnyOrder("aplicado", "rechazado");
    }

    @Test
    void informaQueElPacienteNoExiste() {
        cliente.get().uri("/triage/pacientes/{id}", UUID.randomUUID()).exchange().expectStatus().isNotFound();
        cambiarEstado(UUID.randomUUID().toString(), "ALTA").expectStatus().isNotFound();
    }

    @Test
    void respondeNoDisponibleSiSeAgotanLasConexiones() {
        var ocupadas = Flux.range(0, 2).concatMap(i -> conexiones.create()).collectList().block();
        try {
            registrar(PACIENTE_CRITICO).expectStatus().isEqualTo(503);
        } finally {
            Flux.fromIterable(ocupadas).concatMap(Connection::close).blockLast();
        }
        registrar(PACIENTE_CRITICO).expectStatus().isCreated();
    }

    private String idDeNuevoPaciente() {
        registrar(PACIENTE_CRITICO).expectStatus().isCreated();
        return unicaFila("SELECT id FROM pacientes").get("id").toString();
    }

    private WebTestClient.ResponseSpec cambiarEstado(String id, String estado) {
        return cliente.patch().uri("/triage/pacientes/{id}/estado", id)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("estado", estado))
                .exchange();
    }

    private WebTestClient.ResponseSpec registrar(String cuerpo) {
        return cliente.post().uri("/triage/pacientes")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(cuerpo)
                .exchange();
    }

    private Map<String, Object> unicaFila(String consulta) {
        return baseDatos.sql(consulta).fetch().one().block();
    }
}
