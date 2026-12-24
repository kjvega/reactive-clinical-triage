package com.vidacruz.triage.reports;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

@Repository
class OperationReportRepository {

    /**
     * Patients belong to the hour in which they registered. The wait ends at the first entry into
     * consultation, taken from the audit because the patient only keeps the current status.
     */
    private static final String HOURLY_OPERATION = """
            WITH registered AS (
                SELECT id, level, registered_at, date_trunc('hour', registered_at, 'UTC') AS hour
                FROM patients
                WHERE registered_at >= :from AND registered_at < :to
            ),
            consultations AS (
                SELECT audit.patient_id, audit.occurred_at,
                       ROW_NUMBER() OVER (PARTITION BY audit.patient_id ORDER BY audit.occurred_at, audit.id) AS entry
                FROM clinical_audit AS audit
                JOIN registered ON registered.id = audit.patient_id
                WHERE audit.event_type = 'paciente_en_consulta'
            ),
            waits AS (
                SELECT registered.hour, registered.level,
                       EXTRACT(EPOCH FROM first_entry.occurred_at - registered.registered_at) / 60 AS minutes
                FROM registered
                LEFT JOIN consultations AS first_entry
                       ON first_entry.patient_id = registered.id AND first_entry.entry = 1
            )
            SELECT hour,
                   count(*) AS total,
                   count(*) FILTER (WHERE level = 'CRITICO') AS critical,
                   count(*) FILTER (WHERE level = 'URGENTE') AS urgent,
                   count(*) FILTER (WHERE level = 'URGENTE_2') AS urgent2,
                   count(*) FILTER (WHERE level = 'NO_URGENTE') AS non_urgent,
                   count(*) FILTER (WHERE level = 'NO_URGENTE_2') AS non_urgent2,
                   count(minutes) AS attended,
                   round(avg(minutes), 2) AS average_wait,
                   round(CAST(percentile_cont(0.95) WITHIN GROUP (ORDER BY minutes) AS numeric), 2) AS p95_wait
            FROM waits
            GROUP BY hour
            ORDER BY hour
            """;

    private final DatabaseClient database;

    OperationReportRepository(DatabaseClient database) {
        this.database = database;
    }

    /** Includes {@code from} and excludes {@code to}. Hours without patients are left out. */
    Flux<HourlyOperation> hourlyOperation(Instant from, Instant to) {
        return database.sql(HOURLY_OPERATION)
                .bind("from", from)
                .bind("to", to)
                .map((row, metadata) -> new HourlyOperation(
                        row.get("hour", Instant.class),
                        row.get("total", Long.class),
                        row.get("critical", Long.class),
                        row.get("urgent", Long.class),
                        row.get("urgent2", Long.class),
                        row.get("non_urgent", Long.class),
                        row.get("non_urgent2", Long.class),
                        row.get("attended", Long.class),
                        row.get("average_wait", BigDecimal.class),
                        row.get("p95_wait", BigDecimal.class)))
                .all();
    }
}
