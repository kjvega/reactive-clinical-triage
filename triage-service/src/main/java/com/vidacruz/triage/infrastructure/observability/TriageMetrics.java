package com.vidacruz.triage.infrastructure.observability;

import com.vidacruz.triage.domain.TriageLevel;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Las registra quien llama a los servicios, una vez confirmada la transacción. */
@Component
public class TriageMetrics {

    private final Map<TriageLevel, Counter> classified = new EnumMap<>(TriageLevel.class);
    private final Map<TriageLevel, Counter> escalated = new EnumMap<>(TriageLevel.class);

    /** Crea todos los contadores al arrancar, para que un nivel sin pacientes muestre cero en lugar de nada. */
    TriageMetrics(MeterRegistry registry) {
        for (var level : TriageLevel.values()) {
            classified.put(level, Counter.builder("triage.patients.classified")
                    .description("Registered patients by triage level")
                    .tag("level", level.name())
                    .register(registry));
            escalated.put(level, Counter.builder("triage.patients.escalated")
                    .description("Patients who exceeded their maximum waiting time")
                    .tag("level", level.name())
                    .register(registry));
        }
    }

    public void patientClassified(TriageLevel level) {
        classified.get(level).increment();
    }

    public void patientEscalated(TriageLevel level) {
        escalated.get(level).increment();
    }
}
