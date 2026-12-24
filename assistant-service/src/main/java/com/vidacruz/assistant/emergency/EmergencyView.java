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

/** Active patients per level, kept in Redis from triage events. */
@Component
class EmergencyView {

    private static final String PATIENT_KEY = "emergency:patient:";
    private static final String ACTIVE_KEY = "emergency:active";
    private static final String PARTITION_KEY = "emergency:partition:";

    /** Discharged patients are remembered for a while so that a late duplicate does not bring them back. */
    private static final Duration DISCHARGED_MEMORY = Duration.ofDays(7);

    private final ReactiveStringRedisTemplate redis;
    private final RedisScript<Long> applyEvent;

    /** Reads the script once: a {@code RedisScript} made from a resource reads its file on every call. */
    EmergencyView(
            ReactiveStringRedisTemplate redis,
            @Value("classpath:scripts/apply-patient-event.lua") Resource script) throws IOException {
        this.redis = redis;
        this.applyEvent = RedisScript.of(script.getContentAsString(StandardCharsets.UTF_8), Long.class);
    }

    /** Runs as one atomic script. Events that are not newer than the last one applied are ignored. */
    Mono<Void> apply(PatientEvent event, int partition) {
        var keys = List.of(PATIENT_KEY + event.pacienteId(), ACTIVE_KEY, PARTITION_KEY + partition);
        var arguments = List.of(
                String.valueOf(event.versionPaciente()),
                event.nivel().name(),
                event.isActive() ? "1" : "0",
                String.valueOf(DISCHARGED_MEMORY.toSeconds()));
        return redis.execute(applyEvent, keys, arguments).then();
    }

    /** False when Redis has no data from the partition, for example after losing its storage. */
    Mono<Boolean> hasDataFrom(int partition) {
        return redis.hasKey(PARTITION_KEY + partition);
    }

    /** The Redis client blocks while it opens a connection, so this must not run on the event loop. */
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
