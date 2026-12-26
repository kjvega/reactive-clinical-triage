package com.vidacruz.triage.reports;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.vidacruz.triage.domain.TriageLevel;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
class ReportController {

    private final OperationReportRepository reports;

    ReportController(OperationReportRepository reports) {
        this.reports = reports;
    }

    @Operation(summary = "Reporte de operación por hora")
    @GetMapping("/triage/reportes/operacion")
    Mono<OperationReportResponse> operation(
            @Parameter(example = "2026-12-24") @RequestParam("desde") String from,
            @Parameter(example = "2026-12-24", description = "Si no lleva hora, incluye ese día completo")
            @RequestParam("hasta") String to) {
        var range = ReportRange.parse(from, to);
        return reports.hourlyOperation(range.from(), range.to())
                .map(HourResponse::from)
                .collectList()
                .map(hours -> new OperationReportResponse(range.from(), range.to(), hours));
    }

    record OperationReportResponse(
            @JsonProperty("desde") Instant from,
            @JsonProperty("hasta") Instant to,
            @JsonProperty("horas") List<HourResponse> hours) {
    }

    record HourResponse(
            @JsonProperty("hora") Instant hour,
            @JsonProperty("totalPacientes") long totalPatients,
            @JsonProperty("pacientesPorNivel") Map<TriageLevel, Long> patientsByLevel,
            @JsonProperty("pacientesAtendidos") long attendedPatients,
            @JsonProperty("esperaPromedioMinutos") BigDecimal averageWaitMinutes,
            @JsonProperty("esperaP95Minutos") BigDecimal p95WaitMinutes) {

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
