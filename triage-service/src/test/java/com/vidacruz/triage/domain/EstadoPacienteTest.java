package com.vidacruz.triage.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EstadoPacienteTest {

    @ParameterizedTest(name = "{0} -> {1}: {2}")
    @CsvSource({
            "REGISTRADO,  REGISTRADO,  false",
            "REGISTRADO,  EN_CONSULTA, true",
            "REGISTRADO,  ALTA,        true",
            "EN_CONSULTA, REGISTRADO,  false",
            "EN_CONSULTA, EN_CONSULTA, false",
            "EN_CONSULTA, ALTA,        true",
            "ALTA,        REGISTRADO,  false",
            "ALTA,        EN_CONSULTA, false",
            "ALTA,        ALTA,        false"
    })
    void soloPermiteLasTransicionesDelFlujoClinico(EstadoPaciente actual, EstadoPaciente nuevo, boolean permitida) {
        assertThat(actual.puedeCambiarA(nuevo)).isEqualTo(permitida);
    }
}
