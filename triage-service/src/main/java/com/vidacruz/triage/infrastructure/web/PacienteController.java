package com.vidacruz.triage.infrastructure.web;

import com.vidacruz.triage.application.RegistroPacienteService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/triage/pacientes")
class PacienteController {

    private final RegistroPacienteService registro;

    PacienteController(RegistroPacienteService registro) {
        this.registro = registro;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Mono<RegistroPacienteResponse> registrar(@Valid @RequestBody RegistroPacienteRequest solicitud) {
        return registro.registrar(solicitud.aDatosIngreso()).map(RegistroPacienteResponse::desde);
    }
}
