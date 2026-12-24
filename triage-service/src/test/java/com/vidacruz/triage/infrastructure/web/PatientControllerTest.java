package com.vidacruz.triage.infrastructure.web;

import static org.mockito.Mockito.verifyNoInteractions;

import com.vidacruz.triage.application.PatientService;
import com.vidacruz.triage.infrastructure.observability.TriageMetrics;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

@WebFluxTest(PatientController.class)
@Import(SecurityConfig.class)
class PatientControllerTest {

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private PatientService patients;

    @MockitoBean
    private TriageMetrics metrics;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void authenticate() {
        client = client.mutate().defaultHeader(SecurityConfig.API_KEY_HEADER, "test-only-api-key").build();
    }

    @AfterEach
    void invalidRequestNeverReachesService() {
        verifyNoInteractions(patients);
    }

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource({
            "frecuenciaCardiaca, 19", "frecuenciaCardiaca, 251",
            "presionSistolica, 59", "presionSistolica, 261",
            "presionDiastolica, 29", "presionDiastolica, 161",
            "spo2, 69", "spo2, 101", "spo2, 89.9",
            "temperatura, 33.9", "temperatura, 42.1", "temperatura, 38.499",
            "dolor, -1", "dolor, 11",
            "gcs, 2", "gcs, 16",
            "edad, -1", "edad, 121"
    })
    void rejectsOutOfRangeValues(String field, Double value) {
        Object number = value % 1 == 0 ? (Object) value.intValue() : value;
        expectViolationOn(field, requestWith(field, number));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "nombreCompleto", "edad", "frecuenciaCardiaca", "presionSistolica", "presionDiastolica",
            "spo2", "temperatura", "dolor", "gcs", "quejaPrincipal"})
    void rejectsMissingFields(String field) {
        expectViolationOn(field, requestWith(field, null));
    }

    @Test
    void rejectsShortNamePaddedWithSpaces() {
        expectViolationOn("nombreCompleto", requestWith("nombreCompleto", " Al "));
    }

    @Test
    void rejectsTooLongName() {
        expectViolationOn("nombreCompleto", requestWith("nombreCompleto", "a".repeat(101)));
    }

    @Test
    void rejectsDiastolicEqualToSystolic() {
        expectViolationOn("presionDiastolica", requestWith("presionDiastolica", 120));
    }

    @Test
    void reportsFieldWithWrongType() {
        expectViolationOn("edad", requestWith("edad", "treinta"));
    }

    @Test
    void rejectsMalformedJson() {
        send("{").expectStatus().isBadRequest()
                .expectBody().jsonPath("$.detail").isEqualTo("El cuerpo de la solicitud falta o no es un JSON válido");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"estado\": \"DORMIDO\"}", "{\"estado\": 1}", "{}"})
    void rejectsUnknownStatuses(String body) {
        changeStatus("7f1c8a52-54c5-4a0e-9d2c-0f8a1b1f3b11", body).expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errores[0].campo").isEqualTo("estado");
    }

    @Test
    void rejectsMalformedId() {
        changeStatus("123", "{\"estado\": \"ALTA\"}").expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errores[0].campo").isEqualTo("id");
    }

    @Test
    void requiresApiKey() {
        client.mutate().defaultHeaders(headers -> headers.remove(SecurityConfig.API_KEY_HEADER)).build()
                .get().uri("/triage/pacientes/7f1c8a52-54c5-4a0e-9d2c-0f8a1b1f3b11").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void rejectsWrongApiKey() {
        client.mutate().defaultHeaders(headers -> headers.set(SecurityConfig.API_KEY_HEADER, "another-key")).build()
                .get().uri("/triage/pacientes/7f1c8a52-54c5-4a0e-9d2c-0f8a1b1f3b11").exchange()
                .expectStatus().isUnauthorized();
    }

    private WebTestClient.ResponseSpec changeStatus(String id, String body) {
        return client.patch().uri("/triage/pacientes/{id}/estado", id)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange();
    }

    private void expectViolationOn(String field, Map<String, Object> request) {
        send(request).expectStatus().isBadRequest()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.errores.length()").isEqualTo(1)
                .jsonPath("$.errores[0].campo").isEqualTo(field)
                .jsonPath("$.errores[0].mensaje").isNotEmpty();
    }

    private WebTestClient.ResponseSpec send(Object body) {
        return client.post().uri("/triage/pacientes")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange();
    }

    private static Map<String, Object> requestWith(String field, Object value) {
        var request = new HashMap<String, Object>(Map.of(
                "nombreCompleto", "Ana Ruiz", "edad", 54, "frecuenciaCardiaca", 72, "presionSistolica", 120,
                "presionDiastolica", 80, "spo2", 98, "temperatura", 36.5, "dolor", 2, "gcs", 15,
                "quejaPrincipal", "Dolor de cabeza"));
        request.put(field, value);
        return request;
    }
}
