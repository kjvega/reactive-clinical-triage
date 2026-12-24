package com.vidacruz.triage.infrastructure.config;

import com.vidacruz.triage.application.SlaPolicy;
import com.vidacruz.triage.domain.TriageClassifier;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SlaPolicy.class)
class TriageConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    TriageClassifier triageClassifier() {
        return new TriageClassifier();
    }
}
