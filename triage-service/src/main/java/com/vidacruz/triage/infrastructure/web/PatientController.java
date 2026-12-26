package com.vidacruz.triage.infrastructure.web;

import com.vidacruz.triage.application.PatientService;
import com.vidacruz.triage.infrastructure.observability.TriageMetrics;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.time.Clock;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/triage/pacientes")
class PatientController {

    private final PatientService patients;
    private final TriageMetrics metrics;
    private final Clock clock;

    PatientController(PatientService patients, TriageMetrics metrics, Clock clock) {
        this.patients = patients;
        this.metrics = metrics;
        this.clock = clock;
    }

    @Operation(summary = "Registrar y clasificar a un paciente")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Mono<PatientRegistrationResponse> register(@Valid @RequestBody PatientRegistrationRequest request) {
        return patients.register(request.toIntakeData())
                .doOnNext(patient -> metrics.patientClassified(patient.level()))
                .map(PatientRegistrationResponse::from);
    }

    @Operation(summary = "Consultar un paciente")
    @GetMapping("/{id}")
    Mono<PatientResponse> find(@PathVariable UUID id) {
        return patients.find(id).map(patient -> PatientResponse.from(patient, clock.instant()));
    }

    @Operation(
            summary = "Cambiar el estado de un paciente",
            description = "REGISTRADO → EN_CONSULTA → ALTA, o REGISTRADO → ALTA. Cualquier otro cambio devuelve 409.")
    @PatchMapping("/{id}/estado")
    Mono<PatientResponse> changeStatus(
            @PathVariable UUID id, @Valid @RequestBody StatusChangeRequest request) {
        return patients.changeStatus(id, request.status())
                .map(patient -> PatientResponse.from(patient, clock.instant()));
    }
}
