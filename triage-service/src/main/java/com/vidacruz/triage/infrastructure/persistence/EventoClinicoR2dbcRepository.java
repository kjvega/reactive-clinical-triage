package com.vidacruz.triage.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vidacruz.triage.application.EventoClinicoRepository;
import com.vidacruz.triage.domain.EventoClinico;
import io.r2dbc.spi.Parameters;
import io.r2dbc.spi.R2dbcType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

@Repository
class EventoClinicoR2dbcRepository implements EventoClinicoRepository {

    private static final String INSERTAR_AUDITORIA = """
            INSERT INTO auditoria_clinica (
                evento_id, paciente_id, tipo_evento, estado_anterior, estado_nuevo, ocurrido_en)
            VALUES (:eventoId, :pacienteId, :tipo, :estadoAnterior, :estadoNuevo, :ocurridoEn)
            """;

    private static final String INSERTAR_MENSAJE = """
            INSERT INTO outbox (evento_id, clave, mensaje)
            VALUES (:eventoId, :clave, CAST(:mensaje AS jsonb))
            """;

    private final DatabaseClient baseDatos;
    private final ObjectMapper json;

    EventoClinicoR2dbcRepository(DatabaseClient baseDatos, ObjectMapper json) {
        this.baseDatos = baseDatos;
        this.json = json;
    }

    @Override
    public Mono<Void> guardar(EventoClinico evento) {
        return insertarAuditoria(evento).then(insertarMensaje(evento));
    }

    private Mono<Void> insertarAuditoria(EventoClinico evento) {
        var estadoAnterior = evento.estadoAnterior().map(Enum::name).orElse(null);
        return baseDatos.sql(INSERTAR_AUDITORIA)
                .bind("eventoId", evento.id())
                .bind("pacienteId", evento.pacienteId())
                .bind("tipo", evento.tipo().codigo())
                .bind("estadoAnterior", Parameters.in(R2dbcType.VARCHAR, estadoAnterior))
                .bind("estadoNuevo", evento.estadoNuevo().name())
                .bind("ocurridoEn", evento.ocurridoEn())
                .then();
    }

    private Mono<Void> insertarMensaje(EventoClinico evento) {
        return Mono.fromCallable(() -> serializar(evento))
                .flatMap(mensaje -> baseDatos.sql(INSERTAR_MENSAJE)
                        .bind("eventoId", evento.id())
                        .bind("clave", evento.pacienteId().toString())
                        .bind("mensaje", mensaje)
                        .then());
    }

    private String serializar(EventoClinico evento) throws JsonProcessingException {
        return json.writeValueAsString(MensajeEvento.desde(evento));
    }
}
