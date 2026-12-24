package com.vidacruz.triage;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.kafka.KafkaContainer;

@TestConfiguration(proxyBeanMethods = false)
public class KafkaTestConfig {

    private static final KafkaContainer SHARED = new KafkaContainer("apache/kafka:3.9.2");

    @Bean
    @ServiceConnection
    KafkaContainer kafkaContainer() {
        return SHARED;
    }
}
