package com.vidacruz.assistant.protocols;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Mantiene el índice de búsqueda igual al corpus. Solo envía a Gemini las secciones nuevas o modificadas. */
@Component
class ProtocolIndexer {

    private static final Logger log = LoggerFactory.getLogger(ProtocolIndexer.class);

    private final ProtocolRepository repository;
    private final GeminiClient gemini;
    private final Map<String, ProtocolSection> sectionsByFingerprint = new LinkedHashMap<>();

    private volatile boolean complete;

    ProtocolIndexer(
            ProtocolCorpus corpus,
            ProtocolRepository repository,
            GeminiClient gemini,
            @Value("${spring.ai.google.genai.embedding.text.options.model}") String embeddingModel) {
        this.repository = repository;
        this.gemini = gemini;
        corpus.sections().forEach(section -> sectionsByFingerprint.put(fingerprint(embeddingModel, section), section));
    }

    /** Hasta que el índice esté completo, no encontrar nada no significa que no exista un protocolo. */
    boolean isComplete() {
        return complete;
    }

    @Scheduled(fixedDelayString = "${assistant.indexing.retry-interval}")
    Mono<Void> indexPending() {
        // Spring llama a este método una sola vez y se suscribe a su resultado en cada ciclo.
        return Mono.defer(() -> complete ? Mono.empty() : indexMissingSections());
    }

    private Mono<Void> indexMissingSections() {
        return repository.fingerprints()
                .flatMapMany(indexed -> Flux.fromIterable(sectionsByFingerprint.entrySet())
                        .filter(entry -> !indexed.contains(entry.getKey())))
                .concatMap(entry -> index(entry.getKey(), entry.getValue()))
                .then(Mono.defer(() -> repository.deleteAllExcept(sectionsByFingerprint.keySet())))
                .doOnSuccess(done -> {
                    complete = true;
                    log.info("The protocol index is complete");
                })
                .onErrorResume(error -> {
                    log.warn("Could not index the protocols; retrying later. Cause: {}",
                            NestedExceptionUtils.getMostSpecificCause(error).toString());
                    return Mono.empty();
                });
    }

    private Mono<Void> index(String fingerprint, ProtocolSection section) {
        return gemini.embedProtocol(section.searchableText())
                .flatMap(embedding -> repository.save(section, fingerprint, embedding));
    }

    /** Incluye el modelo, porque los embeddings de modelos distintos no se pueden comparar. */
    private static String fingerprint(String embeddingModel, ProtocolSection section) {
        var identity = String.join("\n", embeddingModel, section.protocol(), section.searchableText());
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }
}
