package com.vidacruz.triage.reports;

import com.vidacruz.triage.domain.TriageLevel;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** Component names in the response are the public JSON contract, which is in Spanish. */
@RestController
class ReportController {

    private final OperationReportRepository reports;

    ReportController(OperationReportRepository reports) {
        this.reports = reports;
    }

    @GetMapping("/triage/reportes/operacion")
    Mono<OperationReportResponse> operation(@RequestParam("desde") String from, @RequestParam("hasta") String to) {
        var range = ReportRange.parse(from, to);
        return reports.hourlyOperation(range.from(), range.to())
                .map(HourResponse::from)
                .collectList()
                .map(hours -> new OperationReportResponse(range.from(), range.to(), hours));
    }

    record OperationReportResponse(Instant desde, Instant hasta, List<HourResponse> horas) {
    }

    record HourResponse(
            Instant hora,
            long totalPacientes,
            Map<TriageLevel, Long> pacientesPorNivel,
            long pacientesAtendidos,
            BigDecimal esperaPromedioMinutos,
            BigDecimal esperaP95Minutos) {

        static HourResponse from(HourlyOperation operation) {
            var byLevel = new EnumMap<TriageLevel, Long>(TriageLevel.class);
            byLevel.put(TriageLevel.CRITICO, operation.critical());
            byLevel.put(TriageLevel.URGENTE, operation.urgent());
            byLevel.put(TriageLevel.URGENTE_2, operation.urgent2());
            byLevel.put(TriageLevel.NO_URGENTE, operation.nonUrgent());
            byLevel.put(TriageLevel.NO_URGENTE_2, operation.nonUrgent2());
            return new HourResponse(
                    operation.hour(),
                    operation.total(),
                    byLevel,
                    operation.attended(),
                    operation.averageWait(),
                    operation.p95Wait());
        }
    }
}
