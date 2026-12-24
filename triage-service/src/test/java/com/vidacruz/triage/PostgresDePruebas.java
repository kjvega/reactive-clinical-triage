package com.vidacruz.triage;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.r2dbc.core.DatabaseClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class PostgresDePruebas {

    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgres() {
        return new PostgreSQLContainer<>(
                DockerImageName.parse("pgvector/pgvector:0.8.7-pg17").asCompatibleSubstituteFor("postgres"));
    }

    public static void vaciarTablas(DatabaseClient baseDatos) {
        baseDatos.sql("""
                ALTER TABLE auditoria_clinica DISABLE TRIGGER auditoria_inmutable;
                TRUNCATE pacientes, auditoria_clinica, outbox;
                ALTER TABLE auditoria_clinica ENABLE TRIGGER auditoria_inmutable;
                """).then().block();
    }
}
