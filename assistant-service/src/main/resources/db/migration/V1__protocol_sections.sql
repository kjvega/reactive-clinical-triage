-- The vector extension is created by infra/postgres/create-assistant-db.sql, because it needs a superuser.
CREATE TABLE protocol_sections (
    protocol     varchar(20)  NOT NULL,
    section      varchar(100) NOT NULL,
    title        varchar(200) NOT NULL,
    content      text         NOT NULL,
    fingerprint  char(64)     NOT NULL,
    embedding    vector(768)  NOT NULL,
    PRIMARY KEY (protocol, section)
);
