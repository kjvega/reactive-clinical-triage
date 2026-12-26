package com.vidacruz.assistant;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import reactor.blockhound.BlockingOperationError;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** Demuestra que el detector está activo; si no, las demás pruebas podrían ocultar una llamada bloqueante. */
class BlockingCallDetectionTest {

    @Test
    void blockingAReactiveThreadFails() {
        var blocking = Mono.fromCallable(() -> {
            Thread.sleep(1);
            return true;
        }).subscribeOn(Schedulers.parallel());

        assertThatThrownBy(blocking::block).hasCauseInstanceOf(BlockingOperationError.class);
    }
}
