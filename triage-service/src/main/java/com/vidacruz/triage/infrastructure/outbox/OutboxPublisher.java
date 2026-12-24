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
 * Publishes pending messages one by one and in limited batches. If Kafka is slow, messages wait in
 * PostgreSQL instead of piling up in memory.
 *
 * <p>A message may be published twice if the process dies between sending and committing, so consumers
 * must discard duplicates.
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
     * {@code fixedDelay} waits for the previous cycle, so a process never runs two at once. Spring calls this
     * method once and subscribes to its result in every cycle, so the state must be read on subscription.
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

    /** Done here and not at startup so that the service can start while Kafka is unavailable. */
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

    /** {@code send} may block while it looks for the broker, so it must not run on the event loop. */
    private Mono<Void> send(PendingMessage message) {
        return Mono.fromFuture(() -> kafka.send(message.toKafka()))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorMap(SendFailedException::new)
                .then();
    }

    /** Completes normally so that messages sent before the failure are committed. */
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
