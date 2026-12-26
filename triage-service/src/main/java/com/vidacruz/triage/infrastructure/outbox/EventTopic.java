package com.vidacruz.triage.infrastructure.outbox;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration(proxyBeanMethods = false)
class EventTopic {

    static final String NAME = "triaje.eventos";

    /** Los eventos no caducan, para que otros servicios puedan reconstruir sus vistas desde cero. */
    @Bean
    NewTopic eventTopicDefinition(
            @Value("${triage.topic.partitions}") int partitions, @Value("${triage.topic.replicas}") int replicas) {
        return TopicBuilder.name(NAME)
                .partitions(partitions)
                .replicas(replicas)
                .config(TopicConfig.RETENTION_MS_CONFIG, "-1")
                .build();
    }
}
