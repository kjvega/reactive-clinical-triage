package com.vidacruz.assistant;

import reactor.blockhound.BlockHound;
import reactor.blockhound.integration.BlockHoundIntegration;

/**
 * En Linux, los números aleatorios, como los de un UUID, se leen de {@code /dev/urandom}. BlockHound ve la lectura
 * de un archivo, pero ese dispositivo nunca espera.
 */
public class RandomNumbersIntegration implements BlockHoundIntegration {

    @Override
    public void applyTo(BlockHound.Builder builder) {
        builder.allowBlockingCallsInside("java.security.SecureRandom", "nextBytes");
    }
}
