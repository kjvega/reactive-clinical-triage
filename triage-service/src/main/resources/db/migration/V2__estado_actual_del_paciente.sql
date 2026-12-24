ALTER TABLE pacientes
    ADD COLUMN estado_desde timestamptz,
    ADD COLUMN escalado     boolean NOT NULL DEFAULT false;

UPDATE pacientes SET estado_desde = fecha_registro;

ALTER TABLE pacientes ALTER COLUMN estado_desde SET NOT NULL;
