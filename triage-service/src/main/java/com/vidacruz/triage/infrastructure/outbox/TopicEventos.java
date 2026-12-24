package com.vidacruz.triage.infrastructure.outbox;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration(proxyBeanMethods = false)
class TopicEventos {

    static final String NOMBRE = "triaje.eventos";

    /** Los eventos no caducan: permiten reconstruir desde cero las vistas de otros servicios. */
    @Bean
    NewTopic definicionTopic(
            @Value("${triage.topic.particiones}") int particiones, @Value("${triage.topic.replicas}") int replicas) {
        return TopicBuilder.name(NOMBRE)
                .partitions(particiones)
                .replicas(replicas)
                .config(TopicConfig.RETENTION_MS_CONFIG, "-1")
                .build();
    }
}
