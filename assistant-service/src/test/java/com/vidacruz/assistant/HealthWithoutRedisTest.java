package com.vidacruz.assistant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class HealthWithoutRedisTest {

    @Autowired
    private WebTestClient client;

    @Test
    void staysAliveSoKubernetesDoesNotRestartIt() {
        client.get().uri("/actuator/health/liveness").exchange()
                .expectStatus().isOk();
    }

    @Test
    void isNotReadyForTraffic() {
        client.get().uri("/actuator/health/readiness").exchange()
                .expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.status").isEqualTo("DOWN");
    }

    @Test
    void reportsThatTheViewIsUnavailable() {
        client.get().uri("/asistente/estado-urgencias").header("X-API-Key", "test-only-api-key").exchange()
                .expectStatus().isEqualTo(503);
    }

    @Test
    void requiresApiKey() {
        client.get().uri("/asistente/estado-urgencias").exchange().expectStatus().isUnauthorized();
        client.get().uri("/asistente/estado-urgencias").header("X-API-Key", "another-key").exchange()
                .expectStatus().isUnauthorized();
    }
}
