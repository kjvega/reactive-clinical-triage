package com.vidacruz.triage;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {"spring.r2dbc.url=r2dbc:postgresql://localhost:1/inexistente", "spring.r2dbc.username=triage"})
class SaludSinPostgresTest {

    @Autowired
    private WebTestClient cliente;

    @Test
    void sigueVivoParaQueKubernetesNoLoReinicie() {
        cliente.get().uri("/actuator/health/liveness").exchange()
                .expectStatus().isOk();
    }

    @Test
    void noEstaListoParaRecibirTrafico() {
        cliente.get().uri("/actuator/health/readiness").exchange()
                .expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.status").isEqualTo("DOWN");
    }
}
