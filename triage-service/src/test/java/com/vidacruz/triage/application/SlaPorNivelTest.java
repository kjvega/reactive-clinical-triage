package com.vidacruz.triage.application;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.vidacruz.triage.domain.NivelTriaje;
import java.time.Duration;
import java.util.EnumMap;
import org.junit.jupiter.api.Test;

class SlaPorNivelTest {

    @Test
    void impideArrancarSiFaltaUnNivel() {
        var sla = slaDeUnMinuto();
        sla.remove(NivelTriaje.URGENTE_2);

        assertThatIllegalArgumentException().isThrownBy(() -> new SlaPorNivel(sla))
                .withMessageContaining("URGENTE_2");
    }

    @Test
    void impideArrancarConUnSlaEnCero() {
        var sla = slaDeUnMinuto();
        sla.put(NivelTriaje.CRITICO, Duration.ZERO);

        assertThatIllegalArgumentException().isThrownBy(() -> new SlaPorNivel(sla))
                .withMessageContaining("mayores que cero");
    }

    private static EnumMap<NivelTriaje, Duration> slaDeUnMinuto() {
        var sla = new EnumMap<NivelTriaje, Duration>(NivelTriaje.class);
        for (var nivel : NivelTriaje.values()) {
            sla.put(nivel, Duration.ofMinutes(1));
        }
        return sla;
    }
}
