package com.vidacruz.triage.reports;

import java.math.BigDecimal;
import java.time.Instant;

/** Los tiempos de espera son nulos si ningún paciente registrado en esa hora entró a consulta. */
record HourlyOperation(
        Instant hour,
        long total,
        long critical,
        long urgent,
        long urgent2,
        long nonUrgent,
        long nonUrgent2,
        long attended,
        BigDecimal averageWait,
        BigDecimal p95Wait) {
}
