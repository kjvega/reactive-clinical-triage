package com.vidacruz.assistant.protocols;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

/** Answers questions using only the protocols, or says that none of them covers the question. */
@Service
class ProtocolAssistant {

    private static final Logger log = LoggerFactory.getLogger(ProtocolAssistant.class);

    private static final int MAX_SECTIONS = 4;

    private final ProtocolIndexer indexer;
    private final ProtocolRepository protocols;
    private final GeminiClient gemini;
    private final AnswerVerifier verifier;
    private final double minSimilarity;
    private final String instructions;

    ProtocolAssistant(
            ProtocolIndexer indexer,
            ProtocolRepository protocols,
            GeminiClient gemini,
            AnswerVerifier verifier,
            @Value("${assistant.search.min-similarity}") double minSimilarity,
            @Value("classpath:protocols/instructions.txt") Resource instructions) throws IOException {
        this.indexer = indexer;
        this.protocols = protocols;
        this.gemini = gemini;
        this.verifier = verifier;
        this.minSimilarity = minSimilarity;
        this.instructions = instructions.getContentAsString(StandardCharsets.UTF_8);
    }

    Mono<ProtocolAnswer> answer(String question) {
        if (!indexer.isComplete()) {
            return Mono.error(new LlmUnavailableException("The protocol index is not complete yet"));
        }
        return gemini.embedQuestion(question)
                .flatMap(embedding -> protocols.findSimilar(embedding, minSimilarity, MAX_SECTIONS))
                .flatMap(sections -> sections.isEmpty()
                        ? Mono.just(ProtocolAnswer.NO_PROTOCOL)
                        : answerFrom(sections, question));
    }

    /** A second attempt usually fixes a badly copied quote. After that, no answer is better than a wrong one. */
    private Mono<ProtocolAnswer> answerFrom(List<ProtocolSection> sections, String question) {
        var sources = label(sections);
        return gemini.generateJson(instructions, message(sources, question), AnswerVerifier.SCHEMA)
                .map(modelAnswer -> verifier.verify(modelAnswer, sources))
                .doOnError(UnverifiableAnswerException.class,
                        error -> log.warn("Rejected an answer from the model: {}", error.getMessage()))
                .retryWhen(Retry.max(1)
                        .filter(UnverifiableAnswerException.class::isInstance)
                        .onRetryExhaustedThrow((retry, signal) -> signal.failure()));
    }

    private static Map<String, ProtocolSection> label(List<ProtocolSection> sections) {
        var labeled = new LinkedHashMap<String, ProtocolSection>();
        sections.forEach(section -> labeled.put("F" + (labeled.size() + 1), section));
        return labeled;
    }

    private static String message(Map<String, ProtocolSection> sources, String question) {
        var listed = sources.entrySet().stream()
                .map(source -> "[%s] %s. %s: %s".formatted(
                        source.getKey(),
                        source.getValue().title(),
                        source.getValue().section(),
                        source.getValue().content()))
                .collect(Collectors.joining("\n"));
        return "FUENTES\n" + listed + "\n\nPREGUNTA\n" + question;
    }
}
