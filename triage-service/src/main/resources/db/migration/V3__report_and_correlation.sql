CREATE INDEX idx_patients_registered_at ON patients (registered_at);

-- Identifies the request that caused the event, to follow it across services.
ALTER TABLE outbox ADD COLUMN correlation_id varchar(64);
