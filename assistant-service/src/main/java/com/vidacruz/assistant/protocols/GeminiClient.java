package com.vidacruz.assistant.protocols;

import com.google.genai.errors.ServerException;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.reactor.bulkhead.operator.BulkheadOperator;
import io.github.resilience4j.reactor.circuitbreaker.operator.CircuitBreakerOperator;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingOptions;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingOptions.TaskType;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.util.retry.Retry;

/** Todas las llamadas a Gemini pasan por aquí. Cualquier fallo se informa como {@link LlmUnavailableException}. */
@Component
class GeminiClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);

    private static final Duration TIMEOUT_MARGIN = Duration.ofSeconds(1);
    private static final Duration RETRY_DELAY = Duration.ofMillis(300);

    private final ChatModel chat;
    private final EmbeddingModel embeddings;
    private final CircuitBreaker chatBreaker;
    private final CircuitBreaker fallbackChatBreaker;
    private final CircuitBreaker embeddingsBreaker;
    private final Bulkhead bulkhead;
    private final MeterRegistry metrics;
    private final Duration timeout;
    private final String fallbackChatModel;

    GeminiClient(
            ChatModel chat,
            EmbeddingModel embeddings,
            CircuitBreakerRegistry breakers,
            BulkheadRegistry bulkheads,
            MeterRegistry metrics,
            GeminiProperties properties) {
        this.chat = chat;
        this.embeddings = embeddings;
        this.chatBreaker = breakers.circuitBreaker("gemini-chat");
        this.fallbackChatBreaker = breakers.circuitBreaker("gemini-chat-fallback");
        this.embeddingsBreaker = breakers.circuitBreaker("gemini-embeddings");
        this.bulkhead = bulkheads.bulkhead("gemini");
        this.metrics = metrics;
        this.timeout = properties.timeout().plus(TIMEOUT_MARGIN);
        this.fallbackChatModel = properties.fallbackChatModel();
    }

    Mono<float[]> embedQuestion(String question) {
        return embed(question, TaskType.RETRIEVAL_QUERY);
    }

    Mono<float[]> embedProtocol(String text) {
        return embed(text, TaskType.RETRIEVAL_DOCUMENT);
    }

    /**
     * Devuelve un JSON que cumple el esquema, o un texto vacío si Gemini no da respuesta. Si el modelo principal no
     * está disponible, pregunta a otro, que tiene capacidad y cuota propias.
     */
    Mono<String> generateJson(String instructions, String message, String schema) {
        var messages = List.<Message>of(new SystemMessage(instructions), new UserMessage(message));
        var mainOptions = jsonOptions(schema).build();
        var fallbackOptions = jsonOptions(schema).model(fallbackChatModel).build();
        return chat(chatBreaker, new Prompt(messages, mainOptions))
                .doOnError(error -> log.warn("Asking the fallback model. Cause: {}",
                        NestedExceptionUtils.getMostSpecificCause(error).toString()))
                .onErrorResume(LlmUnavailableException.class,
                        error -> chat(fallbackChatBreaker, new Prompt(messages, fallbackOptions)));
    }

    private static GoogleGenAiChatOptions.Builder jsonOptions(String schema) {
        return GoogleGenAiChatOptions.builder().responseMimeType("application/json").responseSchema(schema);
    }

    private Mono<String> chat(CircuitBreaker breaker, Prompt prompt) {
        return protect(breaker, () -> {
            var result = chat.call(prompt).getResult();
            return result == null || result.getOutput().getText() == null ? "" : result.getOutput().getText();
        });
    }

    private Mono<float[]> embed(String text, TaskType taskType) {
        var options = GoogleGenAiTextEmbeddingOptions.builder().taskType(taskType).build();
        var request = new EmbeddingRequest(List.of(text), options);
        return protect(embeddingsBreaker, () -> embeddings.call(request).getResult().getOutput());
    }

    /** Mide solo las llamadas reales: las que rechaza el circuit breaker o el bulkhead no tienen latencia. */
    private <T> T measure(String operation, Callable<T> call) throws Exception {
        var sample = Timer.start(metrics);
        var outcome = "error";
        try {
            var result = call.call();
            outcome = "success";
            return result;
        } finally {
            sample.stop(Timer.builder("assistant.llm.latency")
                    .description("Duration of the calls to the language model")
                    .tag("operation", operation)
                    .tag("outcome", outcome)
                    .publishPercentileHistogram()
                    .register(metrics));
        }
    }

    /**
     * Spring AI bloquea mientras espera, así que se ejecuta fuera del event loop. El bulkhead va al final: rechazar
     * una llamada porque hay demasiadas en curso no dice nada del estado de Gemini. El reintento va antes del
     * circuit breaker, que así cuenta un fallo solo si el reintento también falla.
     */
    private <T> Mono<T> protect(CircuitBreaker breaker, Callable<T> call) {
        return Mono.fromCallable(() -> measure(breaker.getName(), call))
                .subscribeOn(Schedulers.boundedElastic())
                .timeout(timeout)
                .retryWhen(Retry.fixedDelay(1, RETRY_DELAY)
                        .filter(GeminiClient::isServerError)
                        .onRetryExhaustedThrow((retry, signal) -> signal.failure()))
                .transformDeferred(CircuitBreakerOperator.of(breaker))
                .transformDeferred(BulkheadOperator.of(bulkhead))
                .onErrorMap(LlmUnavailableException::new);
    }

    /** Estos errores suelen ser breves. Repetir una llamada lenta o sin cuota solo empeoraría la situación. */
    private static boolean isServerError(Throwable error) {
        return NestedExceptionUtils.getMostSpecificCause(error) instanceof ServerException;
    }
}
