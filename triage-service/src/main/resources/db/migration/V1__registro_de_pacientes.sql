CREATE TABLE pacientes (
    id                  uuid PRIMARY KEY,
    nombre_completo     varchar(100)  NOT NULL,
    edad                integer       NOT NULL,
    frecuencia_cardiaca integer       NOT NULL,
    presion_sistolica   integer       NOT NULL,
    presion_diastolica  integer       NOT NULL,
    spo2                integer       NOT NULL,
    temperatura         numeric(4, 2) NOT NULL,
    dolor               integer       NOT NULL,
    gcs                 integer       NOT NULL,
    queja_principal     varchar(500)  NOT NULL,
    nivel               varchar(20)   NOT NULL,
    estado              varchar(20)   NOT NULL,
    fecha_registro      timestamptz   NOT NULL,
    sla_vence_en        timestamptz   NOT NULL,
    version             bigint        NOT NULL
);

CREATE TABLE auditoria_clinica (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    evento_id       uuid        NOT NULL UNIQUE,
    paciente_id     uuid        NOT NULL REFERENCES pacientes (id),
    tipo_evento     varchar(40) NOT NULL,
    estado_anterior varchar(20),
    estado_nuevo    varchar(20) NOT NULL,
    ocurrido_en     timestamptz NOT NULL
);

CREATE INDEX idx_auditoria_paciente ON auditoria_clinica (paciente_id, id);

-- La auditoría solo admite altas, incluso si un error de la aplicación intenta modificarla.
CREATE FUNCTION impedir_cambios_en_auditoria() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'La auditoría clínica no se puede modificar ni borrar';
END;
$$;

CREATE TRIGGER auditoria_inmutable
    BEFORE UPDATE OR DELETE OR TRUNCATE ON auditoria_clinica
    FOR EACH STATEMENT EXECUTE FUNCTION impedir_cambios_en_auditoria();

CREATE TABLE outbox (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    evento_id    uuid        NOT NULL UNIQUE,
    clave        varchar(36) NOT NULL,
    mensaje      jsonb       NOT NULL,
    creado_en    timestamptz NOT NULL DEFAULT now(),
    publicado_en timestamptz
);

CREATE INDEX idx_outbox_pendiente ON outbox (id) WHERE publicado_en IS NULL;
