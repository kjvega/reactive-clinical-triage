package com.vidacruz.triage.reports;

import java.math.BigDecimal;
import java.time.Instant;

/** Waiting times are null when none of the patients registered in that hour has entered consultation. */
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
