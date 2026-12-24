package com.vidacruz.assistant;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import reactor.blockhound.BlockingOperationError;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** Proves that the detector is active; otherwise the other tests could hide a blocking call. */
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
