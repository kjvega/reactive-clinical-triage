package com.vidacruz.triage.application;

import com.vidacruz.triage.domain.NivelTriaje;
import java.time.Duration;
import java.util.EnumSet;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("triage")
public record SlaPorNivel(Map<NivelTriaje, Duration> sla) {

    public SlaPorNivel {
        sla = sla == null ? Map.of() : Map.copyOf(sla);
        var sinSla = EnumSet.allOf(NivelTriaje.class);
        sinSla.removeAll(sla.keySet());
        if (!sinSla.isEmpty()) {
            throw new IllegalArgumentException("Falta configurar triage.sla para " + sinSla);
        }
        if (sla.values().stream().anyMatch(duracion -> !duracion.isPositive())) {
            throw new IllegalArgumentException("Los valores de triage.sla deben ser mayores que cero");
        }
    }

    public Duration para(NivelTriaje nivel) {
        return sla.get(nivel);
    }
}
