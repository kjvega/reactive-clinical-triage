package com.vidacruz.assistant.config;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.vidacruz.assistant.protocols.LlmUnavailableException;
import com.vidacruz.assistant.protocols.UnverifiableAnswerException;
import io.lettuce.core.RedisException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.reactive.result.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;

@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private static final String RETRY_AFTER_SECONDS = "30";

    record FieldViolation(@JsonProperty("campo") String field, @JsonProperty("mensaje") String message) {
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> llmUnavailable(LlmUnavailableException error) {
        log.warn("{}: {}", error.getMessage(), NestedExceptionUtils.getMostSpecificCause(error).toString());
        return unavailable("LLM_NO_DISPONIBLE",
                "El asistente de protocolos no está disponible en este momento; consulte el protocolo directamente");
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> unverifiableAnswer(UnverifiableAnswerException error) {
        return unavailable("RESPUESTA_NO_VERIFICABLE",
                "No se pudo verificar la respuesta con los protocolos; consulte el protocolo directamente");
    }

    /** Spring no traduce los errores de una conexión con Redis que ya estaba abierta. */
    @ExceptionHandler({DataAccessException.class, RedisException.class})
    ResponseEntity<ProblemDetail> storageUnavailable(Exception error) {
        log.error("Could not read from storage", error);
        return unavailable("DATOS_NO_DISPONIBLES",
                "El servicio no está disponible en este momento; intente de nuevo");
    }

    private static ResponseEntity<ProblemDetail> unavailable(String code, String detail) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, detail);
        problem.setProperty("codigo", code);
        return ResponseEntity.of(problem).header(HttpHeaders.RETRY_AFTER, RETRY_AFTER_SECONDS).build();
    }

    @Override
    protected Mono<ResponseEntity<Object>> handleWebExchangeBindException(
            WebExchangeBindException error, HttpHeaders headers, HttpStatusCode status, ServerWebExchange exchange) {
        List<FieldViolation> violations = error.getFieldErrors().stream()
                .map(field -> new FieldViolation(
                        jsonName(error.getTarget(), field.getField()), field.getDefaultMessage()))
                .toList();
        var problem = ProblemDetail.forStatusAndDetail(status, "La solicitud contiene datos inválidos");
        problem.setProperty("errores", violations);
        return handleExceptionInternal(error, problem, headers, status, exchange);
    }

    @Override
    protected Mono<ResponseEntity<Object>> handleServerWebInputException(
            ServerWebInputException error, HttpHeaders headers, HttpStatusCode status, ServerWebExchange exchange) {
        var problem = ProblemDetail.forStatusAndDetail(
                status, "El cuerpo de la solicitud falta o no es un JSON válido");
        return handleExceptionInternal(error, problem, headers, status, exchange);
    }

    /** La validación informa el nombre de la variable Java, pero el cliente conoce el del JSON. */
    private static String jsonName(Object request, String property) {
        return Arrays.stream(request.getClass().getRecordComponents())
                .filter(component -> component.getName().equals(property))
                .map(component -> component.getAccessor().getAnnotation(JsonProperty.class))
                .filter(Objects::nonNull)
                .map(JsonProperty::value)
                .findFirst()
                .orElse(property);
    }
}
