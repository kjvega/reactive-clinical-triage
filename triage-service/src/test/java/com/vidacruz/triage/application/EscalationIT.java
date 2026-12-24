package com.vidacruz.triage.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.vidacruz.triage.PostgresTestConfig;
import com.vidacruz.triage.domain.IntakeData;
import com.vidacruz.triage.domain.PatientStatus;
import com.vidacruz.triage.domain.VitalSigns;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.core.publisher.Mono;

@Import(PostgresTestConfig.class)
@SpringBootTest
class EscalationIT {

    @Autowired
    private EscalationService escalation;

    @Autowired
    private PatientService patients;

    @Autowired
    private DatabaseClient database;

    @BeforeEach
    void setUp() {
        PostgresTestConfig.clearTables(database);
    }

    @Test
    void escalatesAnOverduePatientOnlyOnce() {
        var id = registerPatient();
        expireSla();

        escalation.escalateOverdue().block();
        escalation.escalateOverdue().block();

        assertThat(patients.find(id).block().escalated()).isTrue();
        assertThat(escalationTrail()).containsExactly("paciente_escalado REGISTRADO REGISTRADO 2");
    }

    @Test
    void simultaneousChecksEscalateOnlyOnce() {
        registerPatient();
        expireSla();

        Mono.when(escalation.escalateOverdue(), escalation.escalateOverdue(), escalation.escalateOverdue()).block();

        assertThat(escalationTrail()).hasSize(1);
    }

    @ParameterizedTest
    @EnumSource(value = PatientStatus.class, names = {"EN_CONSULTA", "ALTA"})
    void neverEscalatesAPatientWhoIsNoLongerWaiting(PatientStatus status) {
        var id = registerPatient();
        patients.changeStatus(id, status).block();
        expireSla();

        escalation.escalateOverdue().block();

        assertThat(patients.find(id).block().escalated()).isFalse();
        assertThat(escalationTrail()).isEmpty();
    }

    @Test
    void doesNotEscalateBeforeTheDeadline() {
        registerPatient();

        assertThat(escalation.escalateOverdue().block()).isEmpty();
    }

    @Test
    void anEscalatedPatientCanStillEnterConsultation() {
        var id = registerPatient();
        expireSla();
        escalation.escalateOverdue().block();

        var patient = patients.changeStatus(id, PatientStatus.EN_CONSULTA).block();

        assertThat(patient.escalated()).isTrue();
        assertThat(patient.version()).isEqualTo(3);
    }

    private UUID registerPatient() {
        var vitalSigns = new VitalSigns(130, 120, 80, 98, new BigDecimal("36.5"), 2, 15);
        return patients.register(new IntakeData("Ana Ruiz", 54, vitalSigns, "Consulta general")).block().id();
    }

    private void expireSla() {
        database.sql("UPDATE patients SET sla_due_at = now() - interval '1 second'").then().block();
    }

    private List<String> escalationTrail() {
        return database.sql("""
                        SELECT concat_ws(' ', a.event_type, a.previous_status, a.new_status,
                                         o.payload ->> 'versionPaciente')
                        FROM clinical_audit a JOIN outbox o USING (event_id)
                        WHERE a.event_type = 'paciente_escalado'
                        """)
                .mapValue(String.class).all().collectList().block();
    }
}
