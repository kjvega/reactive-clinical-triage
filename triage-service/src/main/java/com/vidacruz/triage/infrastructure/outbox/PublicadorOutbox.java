package com.vidacruz.triage.infrastructure.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Publica los mensajes pendientes de uno en uno y por lotes limitados. Si Kafka va lento, los mensajes
 * esperan en PostgreSQL y no se acumulan en memoria.
 *
 * <p>Un mensaje puede publicarse dos veces si el proceso cae entre el envío y la confirmación, así que
 * los consumidores deben descartar duplicados.
 */
@Component
class PublicadorOutbox {

    private static final Logger log = LoggerFactory.getLogger(PublicadorOutbox.class);

    private final OutboxRepository outbox;
    private final KafkaTemplate<String, String> kafka;
    private final KafkaAdmin administrador;
    private final TransactionalOperator transaccion;
    private final int tamanoLote;

    private volatile boolean topicPreparado;

    PublicadorOutbox(
            OutboxRepository outbox,
            KafkaTemplate<String, String> kafka,
            KafkaAdmin administrador,
            TransactionalOperator transaccion,
            @Value("${triage.outbox.tamano-lote}") int tamanoLote) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.administrador = administrador;
        this.transaccion = transaccion;
        this.tamanoLote = tamanoLote;
    }

    /** {@code fixedDelay} espera a que termine el ciclo anterior: nunca hay dos a la vez en un proceso. */
    @Scheduled(fixedDelayString = "${triage.outbox.intervalo}")
    Mono<Void> publicarPendientes() {
        return prepararTopic()
                .then(Mono.defer(this::publicarLote))
                .onErrorResume(error -> {
                    log.warn("No se pudieron publicar los eventos; se reintentará en el próximo ciclo", error);
                    return Mono.empty();
                });
    }

    /** Se hace aquí y no al arrancar para que el servicio pueda iniciar aunque Kafka no esté disponible. */
    private Mono<Void> prepararTopic() {
        if (topicPreparado) {
            return Mono.empty();
        }
        return Mono.fromCallable(administrador::initialize)
                .subscribeOn(Schedulers.boundedElastic())
                .doOnNext(preparado -> topicPreparado = preparado)
                .then();
    }

    private Mono<Void> publicarLote() {
        return outbox.reservarTurno()
                .filter(turnoObtenido -> turnoObtenido)
                .flatMap(turno -> outbox.pendientes(tamanoLote))
                .flatMapIterable(pendientes -> pendientes)
                .concatMap(mensaje -> enviar(mensaje).then(outbox.marcarPublicado(mensaje)))
                .onErrorResume(EnvioFallidoException.class, this::conservarLoYaPublicado)
                .then()
                .as(transaccion::transactional);
    }

    /** {@code send} puede bloquear mientras busca el broker, por eso no se ejecuta en el event loop. */
    private Mono<Void> enviar(MensajePendiente mensaje) {
        return Mono.fromFuture(() -> kafka.send(TopicEventos.NOMBRE, mensaje.clave(), mensaje.contenido()))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorMap(EnvioFallidoException::new)
                .then();
    }

    /** Termina sin error para confirmar los mensajes que sí se enviaron antes del fallo. */
    private Mono<Void> conservarLoYaPublicado(EnvioFallidoException error) {
        log.warn("Kafka no aceptó un evento; se reintentará en el próximo ciclo", error);
        return Mono.empty();
    }

    private static class EnvioFallidoException extends RuntimeException {

        EnvioFallidoException(Throwable causa) {
            super("Fallo al enviar un evento a Kafka", causa);
        }
    }
}
