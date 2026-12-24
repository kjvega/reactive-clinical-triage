package com.vidacruz.triage.infrastructure.web;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.vidacruz.triage.application.PacienteNoEncontradoException;
import com.vidacruz.triage.domain.DatoInvalidoException;
import com.vidacruz.triage.domain.TransicionInvalidaException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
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
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;

@RestControllerAdvice
class ManejadorErrores extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

    record ErrorCampo(String campo, String mensaje) {
    }

    @ExceptionHandler
    ProblemDetail datoInvalido(DatoInvalidoException error) {
        return datosInvalidos(List.of(new ErrorCampo(error.campo(), error.getMessage())));
    }

    @ExceptionHandler
    ProblemDetail pacienteNoEncontrado(PacienteNoEncontradoException error) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, error.getMessage());
    }

    @ExceptionHandler
    ProblemDetail transicionInvalida(TransicionInvalidaException error) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, error.getMessage());
    }

    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    ProblemDetail baseDatosNoDisponible(Exception error) {
        log.error("No se pudo obtener una conexión a la base de datos", error);
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE, "El servicio no está disponible en este momento; intente de nuevo");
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
        return handleExceptionInternal(error, entradaIlegible(error), cabeceras, estado, intercambio);
    }

    private ProblemDetail entradaIlegible(ServerWebInputException error) {
        if (error.getCause() instanceof TypeMismatchException) {
            var parametro = error.getMethodParameter().getParameterName();
            return datosInvalidos(List.of(new ErrorCampo(parametro, "tiene un formato inválido")));
        }
        if (NestedExceptionUtils.getMostSpecificCause(error) instanceof JsonMappingException conversion
                && !conversion.getPath().isEmpty()) {
            var campo = conversion.getPath().getLast().getFieldName();
            return datosInvalidos(List.of(new ErrorCampo(campo, describir(conversion))));
        }
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "El cuerpo de la solicitud falta o no es un JSON válido");
    }

    private String describir(JsonMappingException conversion) {
        if (conversion instanceof InvalidFormatException formato && formato.getTargetType().isEnum()) {
            return "debe ser uno de " + Arrays.toString(formato.getTargetType().getEnumConstants());
        }
        return "tiene un tipo de dato inválido";
    }

    private ProblemDetail datosInvalidos(List<ErrorCampo> errores) {
        var problema = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "La solicitud contiene datos inválidos");
        problema.setProperty("errores", errores);
        return problema;
    }
}
