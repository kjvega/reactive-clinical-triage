package com.vidacruz.triage.infrastructure.outbox;

import java.util.List;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

@Repository
class OutboxRepository {

    private static final long TURNO_DE_PUBLICACION = 7_201_001L;

    private final DatabaseClient baseDatos;

    OutboxRepository(DatabaseClient baseDatos) {
        this.baseDatos = baseDatos;
    }

    /**
     * Reserva el turno hasta que termine la transacción. Si publicaran varias réplicas a la vez, los
     * mensajes de un mismo paciente podrían llegar desordenados.
     */
    Mono<Boolean> reservarTurno() {
        return baseDatos.sql("SELECT pg_try_advisory_xact_lock(:turno)")
                .bind("turno", TURNO_DE_PUBLICACION)
                .mapValue(Boolean.class)
                .one();
    }

    Mono<List<MensajePendiente>> pendientes(int maximo) {
        return baseDatos.sql("""
                        SELECT id, clave, mensaje::text AS contenido FROM outbox
                        WHERE publicado_en IS NULL ORDER BY id LIMIT :maximo
                        """)
                .bind("maximo", maximo)
                .mapProperties(MensajePendiente.class)
                .all()
                .collectList();
    }

    Mono<Void> marcarPublicado(MensajePendiente mensaje) {
        return baseDatos.sql("UPDATE outbox SET publicado_en = now() WHERE id = :id")
                .bind("id", mensaje.id())
                .then();
    }
}
