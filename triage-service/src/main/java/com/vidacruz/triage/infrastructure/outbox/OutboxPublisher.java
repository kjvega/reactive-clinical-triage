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
 * Publica los mensajes pendientes de uno en uno y en lotes limitados. Si Kafka va lento, los mensajes esperan en
 * PostgreSQL en lugar de acumularse en memoria.
 *
 * <p>Un mensaje puede publicarse dos veces si el proceso muere entre el envío y la confirmación, así que los
 * consumidores deben descartar duplicados.
 */
@Component
class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxRepository outbox;
    private final KafkaTemplate<String, String> kafka;
    private final KafkaAdmin kafkaAdmin;
    private final TransactionalOperator transaction;
    private final int batchSize;

    private volatile boolean topicReady;

    OutboxPublisher(
            OutboxRepository outbox,
            KafkaTemplate<String, String> kafka,
            KafkaAdmin kafkaAdmin,
            TransactionalOperator transaction,
            @Value("${triage.outbox.batch-size}") int batchSize) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.kafkaAdmin = kafkaAdmin;
        this.transaction = transaction;
        this.batchSize = batchSize;
    }

    /**
     * {@code fixedDelay} espera al ciclo anterior, así que un proceso nunca ejecuta dos a la vez. Spring llama a
     * este método una sola vez y se suscribe a su resultado en cada ciclo; por eso el estado se lee al suscribirse.
     */
    @Scheduled(fixedDelayString = "${triage.outbox.interval}")
    Mono<Void> publishPending() {
        return Mono.defer(this::prepareTopic)
                .then(Mono.defer(this::publishBatch))
                .onErrorResume(error -> {
                    log.warn("Could not publish events; retrying in the next cycle", error);
                    return Mono.empty();
                });
    }

    /** Se hace aquí y no al arrancar, para que el servicio pueda iniciar aunque Kafka no esté disponible. */
    private Mono<Void> prepareTopic() {
        if (topicReady) {
            return Mono.empty();
        }
        return Mono.fromCallable(kafkaAdmin::initialize)
                .subscribeOn(Schedulers.boundedElastic())
                .doOnNext(ready -> topicReady = ready)
                .then();
    }

    private Mono<Void> publishBatch() {
        return outbox.acquirePublishingLock()
                .filter(acquired -> acquired)
                .flatMap(lock -> outbox.pending(batchSize))
                .flatMapIterable(pending -> pending)
                .concatMap(message -> send(message).then(outbox.markPublished(message)))
                .onErrorResume(SendFailedException.class, this::keepAlreadyPublished)
                .then()
                .as(transaction::transactional);
    }

    /** {@code send} puede bloquear mientras busca el broker, así que no debe ejecutarse en el event loop. */
    private Mono<Void> send(PendingMessage message) {
        return Mono.fromFuture(() -> kafka.send(message.toKafka()))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorMap(SendFailedException::new)
                .then();
    }

    /** Termina con normalidad para que se confirmen los mensajes enviados antes del fallo. */
    private Mono<Void> keepAlreadyPublished(SendFailedException error) {
        log.warn("Kafka rejected an event; retrying in the next cycle", error);
        return Mono.empty();
    }

    private static class SendFailedException extends RuntimeException {

        SendFailedException(Throwable cause) {
            super("Could not send an event to Kafka", cause);
        }
    }
}
