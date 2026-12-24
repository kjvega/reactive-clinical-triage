package com.vidacruz.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;

import com.vidacruz.triage.application.EventoClinicoRepository;
import java.util.Map;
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
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@Import(PostgresDePruebas.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class RegistroPacienteIT {

    private static final String PACIENTE_CRITICO = """
            {"nombreCompleto": "Ana Ruiz", "edad": 54, "frecuenciaCardiaca": 130, "presionSistolica": 180,
             "presionDiastolica": 110, "spo2": 97, "temperatura": 36.8, "dolor": 8, "gcs": 15,
             "quejaPrincipal": "Dolor torácico"}
            """;

    @Autowired
    private WebTestClient cliente;

    @Autowired
    private DatabaseClient baseDatos;

    @MockitoSpyBean
    private EventoClinicoRepository eventos;

    @BeforeEach
    void vaciarTablas() {
        baseDatos.sql("""
                ALTER TABLE auditoria_clinica DISABLE TRIGGER auditoria_inmutable;
                TRUNCATE pacientes, auditoria_clinica, outbox;
                ALTER TABLE auditoria_clinica ENABLE TRIGGER auditoria_inmutable;
                """).then().block();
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
