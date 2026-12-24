package com.vidacruz.triage.domain;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

/** Evalúa los niveles de mayor a menor gravedad: el primero que se cumple es el definitivo. */
public class ClasificadorTriaje {

    private static final BigDecimal FIEBRE = new BigDecimal("38.0");
    private static final BigDecimal FIEBRE_ALTA = new BigDecimal("38.5");

    private static final Set<String> QUEJAS_ADMINISTRATIVAS = Set.of(
            "documentos",
            "recoleccion de resultados",
            "renovacion de recetario",
            "vacunacion",
            "seguimiento");

    public NivelTriaje clasificar(SignosVitales signos, String quejaPrincipal) {
        if (esCritico(signos)) {
            return NivelTriaje.CRITICO;
        }
        if (esUrgente(signos)) {
            return NivelTriaje.URGENTE;
        }
        if (esUrgenteModerado(signos)) {
            return NivelTriaje.URGENTE_2;
        }
        return esAdministrativa(quejaPrincipal) ? NivelTriaje.NO_URGENTE_2 : NivelTriaje.NO_URGENTE;
    }

    private boolean esCritico(SignosVitales signos) {
        return signos.frecuenciaCardiaca() < 40
                || signos.frecuenciaCardiaca() > 120
                || signos.spo2() < 90
                || signos.presionSistolica() < 90
                || signos.gcs() <= 8;
    }

    private boolean esUrgente(SignosVitales signos) {
        return signos.spo2() <= 93
                || signos.presionSistolica() <= 100
                || signos.temperatura().compareTo(FIEBRE_ALTA) >= 0
                || signos.gcs() <= 13;
    }

    private boolean esUrgenteModerado(SignosVitales signos) {
        return signos.frecuenciaCardiaca() >= 90
                || signos.temperatura().compareTo(FIEBRE) >= 0
                || signos.dolor() >= 7;
    }

    /**
     * Exige coincidencia exacta, sin distinguir tildes ni mayúsculas. Buscar solo la palabra bajaría la
     * prioridad de quejas clínicas como "reacción a la vacunación".
     */
    private boolean esAdministrativa(String quejaPrincipal) {
        return QUEJAS_ADMINISTRATIVAS.contains(normalizar(quejaPrincipal));
    }

    private String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .strip()
                .replaceAll("\\s+", " ");
    }
}
