package com.vidacruz.triage.infrastructure.web;

import static org.mockito.Mockito.verifyNoInteractions;

import com.vidacruz.triage.application.PacienteService;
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

@WebFluxTest(PacienteController.class)
@Import(SeguridadConfig.class)
class PacienteControllerTest {

    @Autowired
    private WebTestClient cliente;

    @MockitoBean
    private PacienteService pacientes;

    @MockitoBean
    private Clock reloj;

    @BeforeEach
    void autenticar() {
        cliente = cliente.mutate().defaultHeader(SeguridadConfig.CABECERA, "clave-solo-para-pruebas").build();
    }

    @AfterEach
    void unaSolicitudInvalidaNuncaLlegaAlServicio() {
        verifyNoInteractions(pacientes);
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
    void rechazaMedidasFueraDeRango(String campo, Double valor) {
        Object numero = valor % 1 == 0 ? (Object) valor.intValue() : valor;
        esperarErrorEn(campo, solicitudCon(campo, numero));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "nombreCompleto", "edad", "frecuenciaCardiaca", "presionSistolica", "presionDiastolica",
            "spo2", "temperatura", "dolor", "gcs", "quejaPrincipal"})
    void rechazaCamposAusentes(String campo) {
        esperarErrorEn(campo, solicitudCon(campo, null));
    }

    @Test
    void rechazaNombreCortoAunqueTengaEspacios() {
        esperarErrorEn("nombreCompleto", solicitudCon("nombreCompleto", " Al "));
    }

    @Test
    void rechazaNombreDemasiadoLargo() {
        esperarErrorEn("nombreCompleto", solicitudCon("nombreCompleto", "a".repeat(101)));
    }

    @Test
    void rechazaDiastolicaIgualALaSistolica() {
        esperarErrorEn("presionDiastolica", solicitudCon("presionDiastolica", 120));
    }

    @Test
    void indicaElCampoConTipoIncorrecto() {
        esperarErrorEn("edad", solicitudCon("edad", "treinta"));
    }

    @Test
    void rechazaJsonMalFormado() {
        enviar("{").expectStatus().isBadRequest()
                .expectBody().jsonPath("$.detail").isEqualTo("El cuerpo de la solicitud falta o no es un JSON válido");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"estado\": \"DORMIDO\"}", "{\"estado\": 1}", "{}"})
    void rechazaEstadosDesconocidos(String cuerpo) {
        cambiarEstado("7f1c8a52-54c5-4a0e-9d2c-0f8a1b1f3b11", cuerpo).expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errores[0].campo").isEqualTo("estado");
    }

    @Test
    void rechazaUnIdMalFormado() {
        cambiarEstado("123", "{\"estado\": \"ALTA\"}").expectStatus().isBadRequest()
                .expectBody().jsonPath("$.errores[0].campo").isEqualTo("id");
    }

    @Test
    void exigeApiKey() {
        cliente.mutate().defaultHeaders(cabeceras -> cabeceras.remove(SeguridadConfig.CABECERA)).build()
                .get().uri("/triage/pacientes/7f1c8a52-54c5-4a0e-9d2c-0f8a1b1f3b11").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void rechazaUnaApiKeyIncorrecta() {
        cliente.mutate().defaultHeaders(cabeceras -> cabeceras.set(SeguridadConfig.CABECERA, "otra-clave")).build()
                .get().uri("/triage/pacientes/7f1c8a52-54c5-4a0e-9d2c-0f8a1b1f3b11").exchange()
                .expectStatus().isUnauthorized();
    }

    private WebTestClient.ResponseSpec cambiarEstado(String id, String cuerpo) {
        return cliente.patch().uri("/triage/pacientes/{id}/estado", id)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(cuerpo)
                .exchange();
    }

    private void esperarErrorEn(String campo, Map<String, Object> solicitud) {
        enviar(solicitud).expectStatus().isBadRequest()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.errores.length()").isEqualTo(1)
                .jsonPath("$.errores[0].campo").isEqualTo(campo)
                .jsonPath("$.errores[0].mensaje").isNotEmpty();
    }

    private WebTestClient.ResponseSpec enviar(Object cuerpo) {
        return cliente.post().uri("/triage/pacientes")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(cuerpo)
                .exchange();
    }

    private static Map<String, Object> solicitudCon(String campo, Object valor) {
        var solicitud = new HashMap<String, Object>(Map.of(
                "nombreCompleto", "Ana Ruiz", "edad", 54, "frecuenciaCardiaca", 72, "presionSistolica", 120,
                "presionDiastolica", 80, "spo2", 98, "temperatura", 36.5, "dolor", 2, "gcs", 15,
                "quejaPrincipal", "Dolor de cabeza"));
        solicitud.put(campo, valor);
        return solicitud;
    }
}
