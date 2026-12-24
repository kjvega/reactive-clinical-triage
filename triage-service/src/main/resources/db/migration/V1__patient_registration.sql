CREATE TABLE patients (
    id                 uuid PRIMARY KEY,
    full_name          varchar(100)  NOT NULL,
    age                integer       NOT NULL,
    heart_rate         integer       NOT NULL,
    systolic_pressure  integer       NOT NULL,
    diastolic_pressure integer       NOT NULL,
    spo2               integer       NOT NULL,
    temperature        numeric(4, 2) NOT NULL,
    pain               integer       NOT NULL,
    gcs                integer       NOT NULL,
    chief_complaint    varchar(500)  NOT NULL,
    level              varchar(20)   NOT NULL,
    status             varchar(20)   NOT NULL,
    status_since       timestamptz   NOT NULL,
    escalated          boolean       NOT NULL,
    registered_at      timestamptz   NOT NULL,
    sla_due_at         timestamptz   NOT NULL,
    version            bigint        NOT NULL
);

CREATE TABLE clinical_audit (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id        uuid        NOT NULL UNIQUE,
    patient_id      uuid        NOT NULL REFERENCES patients (id),
    event_type      varchar(40) NOT NULL,
    previous_status varchar(20),
    new_status      varchar(20) NOT NULL,
    occurred_at     timestamptz NOT NULL
);

CREATE INDEX idx_clinical_audit_patient ON clinical_audit (patient_id, id);

-- The audit is append-only, even if an application bug tries to change it.
CREATE FUNCTION reject_audit_changes() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'The clinical audit cannot be modified or deleted';
END;
$$;

CREATE TRIGGER immutable_audit
    BEFORE UPDATE OR DELETE OR TRUNCATE ON clinical_audit
    FOR EACH STATEMENT EXECUTE FUNCTION reject_audit_changes();

CREATE TABLE outbox (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id     uuid        NOT NULL UNIQUE,
    message_key  varchar(36) NOT NULL,
    payload      jsonb       NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    published_at timestamptz
);

CREATE INDEX idx_outbox_pending ON outbox (id) WHERE published_at IS NULL;
