package com.vidacruz.assistant.protocols;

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

/** Component names in the request and response are the public JSON contract, which is in Spanish. */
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
        return assistant.answer(request.pregunta()).map(AnswerResponse::from);
    }

    record QuestionRequest(
            @NotBlank(message = "es obligatoria")
            @Size(max = 500, message = "debe tener como máximo 500 caracteres")
            @Schema(example = "¿Cuándo se administra el primer antibiótico en sepsis?")
            String pregunta) {
    }

    record AnswerResponse(String respuesta, List<SourceResponse> fuentes) {

        static AnswerResponse from(ProtocolAnswer answer) {
            var sources = answer.sources().stream()
                    .map(source -> new SourceResponse(source.protocol(), source.section()))
                    .toList();
            return new AnswerResponse(answer.text(), sources);
        }
    }

    record SourceResponse(String protocolo, String seccion) {
    }
}
