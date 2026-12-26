package com.vidacruz.triage.domain;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

/** Evalúa los niveles del más grave al más leve: la primera coincidencia es definitiva. */
public class TriageClassifier {

    private static final BigDecimal FEVER = new BigDecimal("38.0");
    private static final BigDecimal HIGH_FEVER = new BigDecimal("38.5");

    private static final Set<String> ADMINISTRATIVE_COMPLAINTS = Set.of(
            "documentos",
            "recoleccion de resultados",
            "renovacion de recetario",
            "vacunacion",
            "seguimiento");

    public TriageLevel classify(VitalSigns vitalSigns, String chiefComplaint) {
        if (isCritical(vitalSigns)) {
            return TriageLevel.CRITICO;
        }
        if (isUrgent(vitalSigns)) {
            return TriageLevel.URGENTE;
        }
        if (isModeratelyUrgent(vitalSigns)) {
            return TriageLevel.URGENTE_2;
        }
        return isAdministrative(chiefComplaint) ? TriageLevel.NO_URGENTE_2 : TriageLevel.NO_URGENTE;
    }

    private boolean isCritical(VitalSigns vitalSigns) {
        return vitalSigns.heartRate() < 40
                || vitalSigns.heartRate() > 120
                || vitalSigns.spo2() < 90
                || vitalSigns.systolicPressure() < 90
                || vitalSigns.gcs() <= 8;
    }

    private boolean isUrgent(VitalSigns vitalSigns) {
        return vitalSigns.spo2() <= 93
                || vitalSigns.systolicPressure() <= 100
                || vitalSigns.temperature().compareTo(HIGH_FEVER) >= 0
                || vitalSigns.gcs() <= 13;
    }

    private boolean isModeratelyUrgent(VitalSigns vitalSigns) {
        return vitalSigns.heartRate() >= 90
                || vitalSigns.temperature().compareTo(FEVER) >= 0
                || vitalSigns.pain() >= 7;
    }

    /**
     * Exige una coincidencia exacta, sin importar tildes ni mayúsculas. Buscar solo la palabra bajaría la prioridad
     * de quejas clínicas como "reacción a la vacunación".
     */
    private boolean isAdministrative(String chiefComplaint) {
        return ADMINISTRATIVE_COMPLAINTS.contains(normalize(chiefComplaint));
    }

    private String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .strip()
                .replaceAll("\\s+", " ");
    }
}
