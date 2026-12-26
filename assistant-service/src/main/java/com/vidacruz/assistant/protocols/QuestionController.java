package com.vidacruz.assistant.protocols;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
class QuestionController {

    private final ProtocolAssistant assistant;

    QuestionController(ProtocolAssistant assistant) {
        this.assistant = assistant;
    }

    @Operation(
            summary = "Preguntar sobre los protocolos clínicos",
            description = "No incluyas datos de pacientes: la pregunta se envía a Gemini.")
    @PostMapping("/asistente/consulta")
    Mono<AnswerResponse> ask(@Valid @RequestBody QuestionRequest request) {
        return assistant.answer(request.question()).map(AnswerResponse::from);
    }

    record QuestionRequest(
            @NotBlank(message = "es obligatoria")
            @Size(max = 500, message = "debe tener como máximo 500 caracteres")
            @Schema(example = "¿Cuándo se administra el primer antibiótico en sepsis?")
            @JsonProperty("pregunta")
            String question) {
    }

    record AnswerResponse(
            @JsonProperty("respuesta") String answer,
            @JsonProperty("fuentes") List<SourceResponse> sources) {

        static AnswerResponse from(ProtocolAnswer answer) {
            var sources = answer.sources().stream()
                    .map(source -> new SourceResponse(source.protocol(), source.section()))
                    .toList();
            return new AnswerResponse(answer.text(), sources);
        }
    }

    record SourceResponse(@JsonProperty("protocolo") String protocol, @JsonProperty("seccion") String section) {
    }
}
