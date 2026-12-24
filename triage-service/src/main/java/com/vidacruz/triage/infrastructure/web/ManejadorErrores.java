package com.vidacruz.triage.infrastructure.web;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.vidacruz.triage.domain.DatoInvalidoException;
import java.util.Comparator;
import java.util.List;
import org.springframework.core.NestedExceptionUtils;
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
class ManejadorErrores extends ResponseEntityExceptionHandler {

    record ErrorCampo(String campo, String mensaje) {
    }

    @ExceptionHandler
    ProblemDetail datoInvalido(DatoInvalidoException error) {
        return datosInvalidos(List.of(new ErrorCampo(error.campo(), error.getMessage())));
    }

    @Override
    protected Mono<ResponseEntity<Object>> handleWebExchangeBindException(
            WebExchangeBindException error, HttpHeaders cabeceras, HttpStatusCode estado, ServerWebExchange intercambio) {
        var errores = error.getFieldErrors().stream()
                .map(campo -> new ErrorCampo(campo.getField(), campo.getDefaultMessage()))
                .sorted(Comparator.comparing(ErrorCampo::campo))
                .toList();
        return handleExceptionInternal(error, datosInvalidos(errores), cabeceras, estado, intercambio);
    }

    @Override
    protected Mono<ResponseEntity<Object>> handleServerWebInputException(
            ServerWebInputException error, HttpHeaders cabeceras, HttpStatusCode estado, ServerWebExchange intercambio) {
        return handleExceptionInternal(error, cuerpoIlegible(error), cabeceras, estado, intercambio);
    }

    private ProblemDetail cuerpoIlegible(ServerWebInputException error) {
        if (NestedExceptionUtils.getMostSpecificCause(error) instanceof JsonMappingException conversion
                && !conversion.getPath().isEmpty()) {
            var campo = conversion.getPath().getLast().getFieldName();
            return datosInvalidos(List.of(new ErrorCampo(campo, "tiene un tipo de dato inválido")));
        }
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "El cuerpo de la solicitud falta o no es un JSON válido");
    }

    private ProblemDetail datosInvalidos(List<ErrorCampo> errores) {
        var problema = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "La solicitud contiene datos inválidos");
        problema.setProperty("errores", errores);
        return problema;
    }
}
