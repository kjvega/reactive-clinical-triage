package com.vidacruz.triage.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TriageClassifierTest {

    private final TriageClassifier classifier = new TriageClassifier();

    @ParameterizedTest(name = "{7} -> {8}")
    @CsvSource({
            "130, 180, 110, 97, 36.8, 8, 15, Dolor torácico,          CRITICO",
            " 95, 150,  95, 91, 37.0, 4, 15, Dificultad para respirar, URGENTE",
            " 88, 130,  85, 98, 38.2, 6, 15, Fiebre,                   URGENTE_2",
            " 72, 120,  80, 99, 36.5, 2, 15, Herida por cortar,        NO_URGENTE",
            " 70, 115,  75, 99, 36.4, 0, 15, Renovación de recetario,  NO_URGENTE_2",
            " 35,  80,  50, 85, 35.9, 0,  6, Inconsciente,             CRITICO"
    })
    void classifiesReferenceCases(
            int fc, int systolic, int diastolic, int spo2, BigDecimal temperature, int pain, int gcs,
            String complaint, TriageLevel expected) {
        var vitalSigns = new VitalSigns(fc, systolic, diastolic, spo2, temperature, pain, gcs);

        assertThat(classifier.classify(vitalSigns, complaint)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "fc={0} systolic={1} spo2={2} temp={3} pain={4} gcs={5} -> {6}")
    @CsvSource({
            " 39, 120, 98, 36.5,  0, 15, CRITICO",
            " 40, 120, 98, 36.5,  0, 15, NO_URGENTE",
            " 89, 120, 98, 36.5,  0, 15, NO_URGENTE",
            " 90, 120, 98, 36.5,  0, 15, URGENTE_2",
            "120, 120, 98, 36.5,  0, 15, URGENTE_2",
            "121, 120, 98, 36.5,  0, 15, CRITICO",
            " 70,  89, 98, 36.5,  0, 15, CRITICO",
            " 70,  90, 98, 36.5,  0, 15, URGENTE",
            " 70, 100, 98, 36.5,  0, 15, URGENTE",
            " 70, 101, 98, 36.5,  0, 15, NO_URGENTE",
            " 70, 120, 89, 36.5,  0, 15, CRITICO",
            " 70, 120, 90, 36.5,  0, 15, URGENTE",
            " 70, 120, 93, 36.5,  0, 15, URGENTE",
            " 70, 120, 94, 36.5,  0, 15, NO_URGENTE",
            " 70, 120, 98, 37.99, 0, 15, NO_URGENTE",
            " 70, 120, 98, 38.0,  0, 15, URGENTE_2",
            " 70, 120, 98, 38.49, 0, 15, URGENTE_2",
            " 70, 120, 98, 38.5,  0, 15, URGENTE",
            " 70, 120, 98, 36.5,  6, 15, NO_URGENTE",
            " 70, 120, 98, 36.5,  7, 15, URGENTE_2",
            " 70, 120, 98, 36.5,  0,  8, CRITICO",
            " 70, 120, 98, 36.5,  0,  9, URGENTE",
            " 70, 120, 98, 36.5,  0, 13, URGENTE",
            " 70, 120, 98, 36.5,  0, 14, NO_URGENTE"
    })
    void respectsLevelBoundaries(
            int fc, int systolic, int spo2, BigDecimal temperature, int pain, int gcs, TriageLevel expected) {
        var vitalSigns = new VitalSigns(fc, systolic, 60, spo2, temperature, pain, gcs);

        assertThat(classifier.classify(vitalSigns, "Consulta general")).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "documentos,                   NO_URGENTE_2",
            "RECOLECCIÓN  de resultados,   NO_URGENTE_2",
            "vacunacion,                   NO_URGENTE_2",
            "Seguimiento,                  NO_URGENTE_2",
            "Reacción a la vacunación,     NO_URGENTE"
    })
    void matchesOnlyExactAdministrativeComplaints(String complaint, TriageLevel expected) {
        assertThat(classifier.classify(normalVitalSigns(), complaint)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"130, CRITICO", "95, URGENTE_2"})
    void administrativeComplaintNeverLowersSeverity(int fc, TriageLevel expected) {
        var vitalSigns = new VitalSigns(fc, 120, 80, 98, new BigDecimal("36.5"), 0, 15);

        assertThat(classifier.classify(vitalSigns, "vacunación")).isEqualTo(expected);
    }

    private static VitalSigns normalVitalSigns() {
        return new VitalSigns(70, 120, 80, 98, new BigDecimal("36.5"), 0, 15);
    }
}
