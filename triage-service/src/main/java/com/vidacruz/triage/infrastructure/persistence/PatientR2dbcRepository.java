package com.vidacruz.triage.infrastructure.persistence;

import com.vidacruz.triage.application.PatientRepository;
import com.vidacruz.triage.domain.IntakeData;
import com.vidacruz.triage.domain.Patient;
import com.vidacruz.triage.domain.PatientStatus;
import com.vidacruz.triage.domain.TriageLevel;
import com.vidacruz.triage.domain.VitalSigns;
import io.r2dbc.spi.Readable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

@Repository
class PatientR2dbcRepository implements PatientRepository {

    private static final String INSERT = """
            INSERT INTO patients (
                id, full_name, age, heart_rate, systolic_pressure, diastolic_pressure,
                spo2, temperature, pain, gcs, chief_complaint, level, status, status_since, escalated,
                registered_at, sla_due_at, version)
            VALUES (
                :id, :fullName, :age, :heartRate, :systolicPressure, :diastolicPressure,
                :spo2, :temperature, :pain, :gcs, :chiefComplaint, :level, :status, :statusSince, :escalated,
                :registeredAt, :slaDueAt, :version)
            """;

    private static final String FIND = "SELECT * FROM patients WHERE id = :id";

    private static final String UPDATE_STATUS = """
            UPDATE patients SET status = :status, status_since = :statusSince, version = :version
            WHERE id = :id
            """;

    /** Salta las filas bloqueadas: quien tiene el bloqueo ya está escalando a ese paciente o cambiando su estado. */
    private static final String ESCALATE_OVERDUE = """
            UPDATE patients SET escalated = true, version = version + 1
            WHERE id IN (
                SELECT id FROM patients
                WHERE status = 'REGISTRADO' AND NOT escalated AND sla_due_at < :now
                ORDER BY sla_due_at
                LIMIT :limit
                FOR UPDATE SKIP LOCKED)
            RETURNING *
            """;

    private final DatabaseClient database;

    PatientR2dbcRepository(DatabaseClient database) {
        this.database = database;
    }

    @Override
    public Mono<Void> insert(Patient patient) {
        var intake = patient.intake();
        var vitalSigns = intake.vitalSigns();
        return database.sql(INSERT)
                .bind("id", patient.id())
                .bind("fullName", intake.fullName())
                .bind("age", intake.age())
                .bind("heartRate", vitalSigns.heartRate())
                .bind("systolicPressure", vitalSigns.systolicPressure())
                .bind("diastolicPressure", vitalSigns.diastolicPressure())
                .bind("spo2", vitalSigns.spo2())
                .bind("temperature", vitalSigns.temperature())
                .bind("pain", vitalSigns.pain())
                .bind("gcs", vitalSigns.gcs())
                .bind("chiefComplaint", intake.chiefComplaint())
                .bind("level", patient.level().name())
                .bind("status", patient.status().name())
                .bind("statusSince", patient.statusSince())
                .bind("escalated", patient.escalated())
                .bind("registeredAt", patient.registeredAt())
                .bind("slaDueAt", patient.slaDueAt())
                .bind("version", patient.version())
                .then();
    }

    @Override
    public Mono<Patient> find(UUID id) {
        return query(FIND, id);
    }

    @Override
    public Mono<Patient> findForUpdate(UUID id) {
        return query(FIND + " FOR UPDATE", id);
    }

    @Override
    public Mono<Void> updateStatus(Patient patient) {
        return database.sql(UPDATE_STATUS)
                .bind("id", patient.id())
                .bind("status", patient.status().name())
                .bind("statusSince", patient.statusSince())
                .bind("version", patient.version())
                .then();
    }

    @Override
    public Mono<List<Patient>> escalateOverdue(Instant now, int limit) {
        return database.sql(ESCALATE_OVERDUE)
                .bind("now", now)
                .bind("limit", limit)
                .map(PatientR2dbcRepository::toPatient)
                .all()
                .collectList();
    }

    private Mono<Patient> query(String sql, UUID id) {
        return database.sql(sql).bind("id", id).map(PatientR2dbcRepository::toPatient).one();
    }

    private static Patient toPatient(Readable row) {
        var vitalSigns = new VitalSigns(
                row.get("heart_rate", Integer.class),
                row.get("systolic_pressure", Integer.class),
                row.get("diastolic_pressure", Integer.class),
                row.get("spo2", Integer.class),
                row.get("temperature", BigDecimal.class),
                row.get("pain", Integer.class),
                row.get("gcs", Integer.class));
        var intake = new IntakeData(
                row.get("full_name", String.class),
                row.get("age", Integer.class),
                vitalSigns,
                row.get("chief_complaint", String.class));
        return new Patient(
                row.get("id", UUID.class),
                intake,
                TriageLevel.valueOf(row.get("level", String.class)),
                PatientStatus.valueOf(row.get("status", String.class)),
                row.get("status_since", Instant.class),
                row.get("escalated", Boolean.class),
                row.get("registered_at", Instant.class),
                row.get("sla_due_at", Instant.class),
                row.get("version", Long.class));
    }
}
