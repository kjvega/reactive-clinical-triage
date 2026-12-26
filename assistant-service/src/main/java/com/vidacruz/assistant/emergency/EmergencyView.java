package com.vidacruz.assistant.emergency;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** Pacientes activos por nivel, guardados en Redis a partir de los eventos de triaje. */
@Component
class EmergencyView {

    private static final String PATIENT_KEY = "emergency:patient:";
    private static final String ACTIVE_KEY = "emergency:active";
    private static final String PARTITION_KEY = "emergency:partition:";

    /** Los pacientes dados de alta se recuerdan un tiempo, para que un duplicado tardío no los reactive. */
    private static final Duration DISCHARGED_MEMORY = Duration.ofDays(7);

    private final ReactiveStringRedisTemplate redis;
    private final RedisScript<Long> applyEvent;

    /** Lee el script una sola vez: un {@code RedisScript} creado desde un recurso lee su archivo en cada llamada. */
    EmergencyView(
            ReactiveStringRedisTemplate redis,
            @Value("classpath:scripts/apply-patient-event.lua") Resource script) throws IOException {
        this.redis = redis;
        this.applyEvent = RedisScript.of(script.getContentAsString(StandardCharsets.UTF_8), Long.class);
    }

    /** Se ejecuta como un script atómico. Ignora los eventos que no son más nuevos que el último aplicado. */
    Mono<Void> apply(PatientEvent event, int partition) {
        var keys = List.of(PATIENT_KEY + event.patientId(), ACTIVE_KEY, PARTITION_KEY + partition);
        var arguments = List.of(
                String.valueOf(event.patientVersion()),
                event.level().name(),
                event.isActive() ? "1" : "0",
                String.valueOf(DISCHARGED_MEMORY.toSeconds()));
        return redis.execute(applyEvent, keys, arguments).then();
    }

    /** Es falso si Redis no tiene datos de la partición, por ejemplo tras perder su almacenamiento. */
    Mono<Boolean> hasDataFrom(int partition) {
        return redis.hasKey(PARTITION_KEY + partition);
    }

    /** El cliente de Redis bloquea mientras abre una conexión, así que esto no debe ejecutarse en el event loop. */
    Mono<Map<TriageLevel, Long>> activePatients() {
        return redis.<String, String>opsForHash().entries(ACTIVE_KEY)
                .collectMap(Map.Entry::getKey, Map.Entry::getValue)
                .map(EmergencyView::withEveryLevel)
                .subscribeOn(Schedulers.boundedElastic());
    }

    private static Map<TriageLevel, Long> withEveryLevel(Map<String, String> stored) {
        var counts = new EnumMap<TriageLevel, Long>(TriageLevel.class);
        for (var level : TriageLevel.values()) {
            counts.put(level, Long.valueOf(stored.getOrDefault(level.name(), "0")));
        }
        return counts;
    }
}
