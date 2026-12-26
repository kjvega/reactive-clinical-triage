package com.vidacruz.assistant;

import static org.assertj.core.api.Assertions.assertThat;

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
    void publishesItsDocumentationWithoutApiKey() {
        var anonymous = client.mutate()
                .defaultHeaders(headers -> headers.remove("X-API-Key"))
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(4 * 1024 * 1024))
                .build();
        anonymous.get().uri("/asistente/docs").exchange()
                .expectStatus().isFound()
                .expectHeader().location("/asistente/swagger-ui/index.html");
        anonymous.get().uri("/asistente/swagger-ui/index.html").exchange()
                .expectStatus().isOk()
                .expectBody().consumeWith(file -> assertThat(file.getResponseBody()).isNotEmpty());
        anonymous.get().uri("/asistente/swagger-ui/swagger-ui-bundle.js").exchange()
                .expectStatus().isOk()
                .expectBody().consumeWith(file -> assertThat(file.getResponseBody()).isNotEmpty());
        anonymous.get().uri("/asistente/docs/openapi").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.paths['/asistente/consulta'].post").exists()
                .jsonPath("$.components.securitySchemes.apiKey.name").isEqualTo("X-API-Key");
    }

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
