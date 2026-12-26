package com.vidacruz.assistant.emergency;

import io.swagger.v3.oas.annotations.Operation;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
class EmergencyController {

    private final EmergencyView view;

    EmergencyController(EmergencyView view) {
        this.view = view;
    }

    @Operation(summary = "Ver los pacientes activos por nivel de triaje")
    @GetMapping("/asistente/estado-urgencias")
    Mono<EmergencyStatusResponse> status() {
        return view.activePatients().map(EmergencyStatusResponse::from);
    }

    /** Component names are the public JSON contract, which is in Spanish. */
    record EmergencyStatusResponse(long totalActivos, Map<TriageLevel, Long> activosPorNivel) {

        static EmergencyStatusResponse from(Map<TriageLevel, Long> activePatients) {
            var total = activePatients.values().stream().mapToLong(Long::longValue).sum();
            return new EmergencyStatusResponse(total, activePatients);
        }
    }
}
