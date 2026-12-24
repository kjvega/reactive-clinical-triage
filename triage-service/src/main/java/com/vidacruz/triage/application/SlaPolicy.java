package com.vidacruz.triage.application;

import com.vidacruz.triage.domain.TriageLevel;
import java.time.Duration;
import java.util.EnumSet;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("triage")
public record SlaPolicy(Map<TriageLevel, Duration> sla) {

    public SlaPolicy {
        sla = sla == null ? Map.of() : Map.copyOf(sla);
        var missing = EnumSet.allOf(TriageLevel.class);
        missing.removeAll(sla.keySet());
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Missing triage.sla for " + missing);
        }
        if (sla.values().stream().anyMatch(duration -> !duration.isPositive())) {
            throw new IllegalArgumentException("triage.sla values must be greater than zero");
        }
    }

    public Duration forLevel(TriageLevel level) {
        return sla.get(level);
    }
}
