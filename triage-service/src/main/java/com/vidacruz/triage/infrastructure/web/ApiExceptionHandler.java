package com.vidacruz.triage.infrastructure.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.vidacruz.triage.application.PatientNotFoundException;
import com.vidacruz.triage.domain.InvalidBloodPressureException;
import com.vidacruz.triage.domain.InvalidTransitionException;
import com.vidacruz.triage.reports.InvalidReportRangeException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.reactive.result.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.server.MissingRequestValueException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;

@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    record FieldViolation(@JsonProperty("campo") String field, @JsonProperty("mensaje") String message) {
    }

    @ExceptionHandler
    ProblemDetail invalidBloodPressure(InvalidBloodPressureException error) {
        return invalidData(List.of(new FieldViolation("presionDiastolica", "debe ser menor que la presión sistólica")));
    }

    @ExceptionHandler
    ProblemDetail invalidReportRange(InvalidReportRangeException error) {
        return invalidData(List.of(new FieldViolation(error.field(), error.getMessage())));
    }

    @ExceptionHandler
    ProblemDetail patientNotFound(PatientNotFoundException error) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, error.getMessage());
    }

    @ExceptionHandler
    ProblemDetail invalidTransition(InvalidTransitionException error) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, error.getMessage());
    }

    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    ProblemDetail databaseUnavailable(Exception error) {
        log.error("Could not get a database connection", error);
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE, "El servicio no está disponible en este momento; intente de nuevo");
    }

    @Override
    protected Mono<ResponseEntity<Object>> handleWebExchangeBindException(
            WebExchangeBindException error, HttpHeaders headers, HttpStatusCode status, ServerWebExchange exchange) {
        var violations = error.getFieldErrors().stream()
                .map(field -> new FieldViolation(
                        jsonName(error.getTarget(), field.getField()), field.getDefaultMessage()))
                .sorted(Comparator.comparing(FieldViolation::field))
                .toList();
        return handleExceptionInternal(error, invalidData(violations), headers, status, exchange);
    }

    @Override
    protected Mono<ResponseEntity<Object>> handleMissingRequestValueException(
            MissingRequestValueException error, HttpHeaders headers, HttpStatusCode status, ServerWebExchange exchange) {
        var problem = invalidData(List.of(new FieldViolation(error.getName(), "es obligatorio")));
        return handleExceptionInternal(error, problem, headers, status, exchange);
    }

    @Override
    protected Mono<ResponseEntity<Object>> handleServerWebInputException(
            ServerWebInputException error, HttpHeaders headers, HttpStatusCode status, ServerWebExchange exchange) {
        return handleExceptionInternal(error, unreadableInput(error), headers, status, exchange);
    }

    private ProblemDetail unreadableInput(ServerWebInputException error) {
        if (error.getCause() instanceof TypeMismatchException) {
            var parameter = error.getMethodParameter().getParameterName();
            return invalidData(List.of(new FieldViolation(parameter, "tiene un formato inválido")));
        }
        if (NestedExceptionUtils.getMostSpecificCause(error) instanceof JsonMappingException mappingError
                && !mappingError.getPath().isEmpty()) {
            var field = mappingError.getPath().getLast().getFieldName();
            return invalidData(List.of(new FieldViolation(field, describe(mappingError))));
        }
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "El cuerpo de la solicitud falta o no es un JSON válido");
    }

    private String describe(JsonMappingException mappingError) {
        if (mappingError instanceof InvalidFormatException formatError && formatError.getTargetType().isEnum()) {
            return "debe ser uno de " + Arrays.toString(formatError.getTargetType().getEnumConstants());
        }
        return "tiene un tipo de dato inválido";
    }

    private ProblemDetail invalidData(List<FieldViolation> violations) {
        var problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "La solicitud contiene datos inválidos");
        problem.setProperty("errores", violations);
        return problem;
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
