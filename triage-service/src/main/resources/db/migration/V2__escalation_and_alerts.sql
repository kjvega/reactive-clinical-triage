CREATE INDEX idx_patients_awaiting_care ON patients (sla_due_at) WHERE status = 'REGISTRADO' AND NOT escalated;

-- One alert per patient, because a patient is escalated only once.
CREATE TABLE alerts (
    patient_id      uuid PRIMARY KEY,
    level           varchar(20) NOT NULL,
    escalated_at    timestamptz NOT NULL,
    attempts        integer     NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    sent_at         timestamptz
);

CREATE INDEX idx_alerts_pending ON alerts (next_attempt_at) WHERE sent_at IS NULL;
