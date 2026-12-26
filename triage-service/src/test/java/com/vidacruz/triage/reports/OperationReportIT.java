package com.vidacruz.triage.reports;

import com.vidacruz.triage.PostgresTestConfig;
import com.vidacruz.triage.application.PatientService;
import com.vidacruz.triage.domain.IntakeData;
import com.vidacruz.triage.domain.PatientStatus;
import com.vidacruz.triage.domain.VitalSigns;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.test.web.reactive.server.WebTestClient.ResponseSpec;

@Import(PostgresTestConfig.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class OperationReportIT {

    private static final int CRITICAL = 130;
    private static final int NON_URGENT = 72;

    @Autowired
    private PatientService patients;

    @Autowired
    private DatabaseClient database;

    @Autowired
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        PostgresTestConfig.clearTables(database);
        client = client.mutate().defaultHeader("X-API-Key", "test-only-api-key").build();
    }

    @Test
    void groupsPatientsByTheHourInWhichTheyRegistered() {
        enterConsultation(register(CRITICAL, "2026-12-24T10:05:00Z"), "2026-12-24T10:15:00Z");
        enterConsultation(register(CRITICAL, "2026-12-24T10:10:00Z"), "2026-12-24T10:30:00Z");
        enterConsultation(register(NON_URGENT, "2026-12-24T10:59:59Z"), "2026-12-24T11:29:59Z");
        register(NON_URGENT, "2026-12-24T12:00:00Z");

        report("2026-12-24T10:00:00Z", "2026-12-24T13:00:00Z").expectStatus().isOk().expectBody().json("""
                {"desde": "2026-12-24T10:00:00Z", "hasta": "2026-12-24T13:00:00Z", "horas": [
                  {"hora": "2026-12-24T10:00:00Z", "totalPacientes": 3,
                   "pacientesPorNivel":
                     {"CRITICO": 2, "URGENTE": 0, "URGENTE_2": 0, "NO_URGENTE": 1, "NO_URGENTE_2": 0},
                   "pacientesAtendidos": 3, "esperaPromedioMinutos": 20.00, "esperaP95Minutos": 29.00},
                  {"hora": "2026-12-24T12:00:00Z", "totalPacientes": 1,
                   "pacientesPorNivel":
                     {"CRITICO": 0, "URGENTE": 0, "URGENTE_2": 0, "NO_URGENTE": 1, "NO_URGENTE_2": 0},
                   "pacientesAtendidos": 0, "esperaPromedioMinutos": null, "esperaP95Minutos": null}]}
                """);
    }

    @Test
    void measuresTheWaitUntilTheFirstEntryIntoConsultation() {
        var id = register(CRITICAL, "2026-12-24T10:00:00Z");
        enterConsultation(id, "2026-12-24T10:04:00Z");
        database.sql("""
                INSERT INTO clinical_audit (event_id, patient_id, event_type, previous_status, new_status, occurred_at)
                VALUES (gen_random_uuid(), :id, 'paciente_en_consulta', 'REGISTRADO', 'EN_CONSULTA', '2026-12-24T10:50:00Z')
                """).bind("id", id).then().block();

        report("2026-12-24", "2026-12-24").expectBody()
                .jsonPath("$.horas[0].totalPacientes").isEqualTo(1)
                .jsonPath("$.horas[0].esperaPromedioMinutos").isEqualTo(4.0);
    }

    @Test
    void doesNotCountAsAttendedAPatientDischargedWithoutConsultation() {
        var id = register(CRITICAL, "2026-12-24T10:00:00Z");
        patients.changeStatus(id, PatientStatus.ALTA).block();

        report("2026-12-24", "2026-12-24").expectBody()
                .jsonPath("$.horas[0].totalPacientes").isEqualTo(1)
                .jsonPath("$.horas[0].pacientesAtendidos").isEqualTo(0);
    }

    @Test
    void includesTheStartAndExcludesTheEnd() {
        register(CRITICAL, "2026-12-24T10:00:00Z");
        register(CRITICAL, "2026-12-24T11:00:00Z");

        report("2026-12-24T10:00:00Z", "2026-12-24T11:00:00Z").expectBody()
                .jsonPath("$.horas.length()").isEqualTo(1)
                .jsonPath("$.horas[0].totalPacientes").isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({
            "2026-12-24, 2026-12-24, 2026-12-24T00:00:00Z, 2026-12-25T00:00:00Z",
            "2026-12-24T08:00, 2026-12-24T09:30, 2026-12-24T08:00:00Z, 2026-12-24T09:30:00Z",
            "2026-12-24T08:00:00-05:00, 2026-12-24T14:00:00.000Z, 2026-12-24T13:00:00Z, 2026-12-24T14:00:00Z"
    })
    void acceptsIsoDatesAndTimes(String from, String to, String expectedFrom, String expectedTo) {
        report(from, to).expectStatus().isOk().expectBody()
                .jsonPath("$.desde").isEqualTo(expectedFrom)
                .jsonPath("$.hasta").isEqualTo(expectedTo)
                .jsonPath("$.horas.length()").isEqualTo(0);
    }

    @ParameterizedTest
    @CsvSource({
            "ayer, 2026-12-24, desde",
            "2026-12-24, 24/12/2026, hasta",
            "2026-12-24, 2026-12-23, hasta",
            "2026-12-24T10:00:00Z, 2026-12-24T10:00:00Z, hasta",
            "2025-01-01, 2026-12-24, hasta"
    })
    void rejectsInvalidRanges(String from, String to, String field) {
        report(from, to).expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errores[0].campo").isEqualTo(field);
    }

    @Test
    void requiresBothDates() {
        client.get().uri("/triage/reportes/operacion?desde=2026-12-24").exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errores[0].campo").isEqualTo("hasta");
    }

    private ResponseSpec report(String from, String to) {
        return client.get().uri("/triage/reportes/operacion?desde={from}&hasta={to}", from, to).exchange();
    }

    private UUID register(int heartRate, String registeredAt) {
        var vitalSigns = new VitalSigns(heartRate, 120, 80, 98, new BigDecimal("36.5"), 2, 15);
        var id = patients.register(new IntakeData("Ana Ruiz", 54, vitalSigns, "Consulta general")).block().id();
        database.sql("UPDATE patients SET registered_at = :registeredAt WHERE id = :id")
                .bind("registeredAt", Instant.parse(registeredAt)).bind("id", id).then().block();
        return id;
    }

    /** La auditoría no se puede modificar, así que la entrada se añade con la hora deseada. */
    private void enterConsultation(UUID id, String time) {
        database.sql("""
                INSERT INTO clinical_audit (event_id, patient_id, event_type, previous_status, new_status, occurred_at)
                VALUES (gen_random_uuid(), :id, 'paciente_en_consulta', 'REGISTRADO', 'EN_CONSULTA', :time)
                """).bind("id", id).bind("time", Instant.parse(time)).then().block();
    }
}
