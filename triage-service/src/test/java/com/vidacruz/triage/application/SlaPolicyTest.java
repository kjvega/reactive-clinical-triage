package com.vidacruz.triage.application;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.vidacruz.triage.domain.TriageLevel;
import java.time.Duration;
import java.util.EnumMap;
import org.junit.jupiter.api.Test;

class SlaPolicyTest {

    @Test
    void rejectsMissingLevel() {
        var sla = oneMinuteSla();
        sla.remove(TriageLevel.URGENTE_2);

        assertThatIllegalArgumentException().isThrownBy(() -> new SlaPolicy(sla))
                .withMessageContaining("URGENTE_2");
    }

    @Test
    void rejectsZeroSla() {
        var sla = oneMinuteSla();
        sla.put(TriageLevel.CRITICO, Duration.ZERO);

        assertThatIllegalArgumentException().isThrownBy(() -> new SlaPolicy(sla))
                .withMessageContaining("greater than zero");
    }

    private static EnumMap<TriageLevel, Duration> oneMinuteSla() {
        var sla = new EnumMap<TriageLevel, Duration>(TriageLevel.class);
        for (var level : TriageLevel.values()) {
            sla.put(level, Duration.ofMinutes(1));
        }
        return sla;
    }
}
