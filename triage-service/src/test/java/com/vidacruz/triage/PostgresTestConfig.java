package com.vidacruz.triage;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.r2dbc.core.DatabaseClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfig {

    private static final PostgreSQLContainer<?> SHARED = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg17").asCompatibleSubstituteFor("postgres"));

    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgres() {
        return SHARED;
    }

    public static void clearTables(DatabaseClient database) {
        database.sql("""
                ALTER TABLE clinical_audit DISABLE TRIGGER immutable_audit;
                TRUNCATE patients, clinical_audit, outbox;
                ALTER TABLE clinical_audit ENABLE TRIGGER immutable_audit;
                """).then().block();
    }
}
