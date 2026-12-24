package com.vidacruz.triage.infrastructure.web;

import com.vidacruz.triage.application.PacienteService;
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
class PacienteController {

    private final PacienteService pacientes;
    private final Clock reloj;

    PacienteController(PacienteService pacientes, Clock reloj) {
        this.pacientes = pacientes;
        this.reloj = reloj;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Mono<RegistroPacienteResponse> registrar(@Valid @RequestBody RegistroPacienteRequest solicitud) {
        return pacientes.registrar(solicitud.aDatosIngreso()).map(RegistroPacienteResponse::desde);
    }

    @GetMapping("/{id}")
    Mono<PacienteResponse> buscar(@PathVariable UUID id) {
        return pacientes.buscar(id).map(paciente -> PacienteResponse.desde(paciente, reloj.instant()));
    }

    @PatchMapping("/{id}/estado")
    Mono<PacienteResponse> cambiarEstado(
            @PathVariable UUID id, @Valid @RequestBody CambioEstadoRequest solicitud) {
        return pacientes.cambiarEstado(id, solicitud.estado())
                .map(paciente -> PacienteResponse.desde(paciente, reloj.instant()));
    }
}
