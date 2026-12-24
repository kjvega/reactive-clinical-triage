package com.vidacruz.triage.infrastructure.config;

import com.vidacruz.triage.application.SlaPorNivel;
import com.vidacruz.triage.domain.ClasificadorTriaje;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SlaPorNivel.class)
class TriageConfig {

    @Bean
    Clock reloj() {
        return Clock.systemUTC();
    }

    @Bean
    ClasificadorTriaje clasificadorTriaje() {
        return new ClasificadorTriaje();
    }
}
