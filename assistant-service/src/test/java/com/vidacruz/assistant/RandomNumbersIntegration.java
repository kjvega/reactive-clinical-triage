package com.vidacruz.assistant;

import reactor.blockhound.BlockHound;
import reactor.blockhound.integration.BlockHoundIntegration;

/**
 * On Linux, random numbers such as those of a UUID are read from {@code /dev/urandom}. BlockHound sees a file
 * being read, but that device never waits.
 */
public class RandomNumbersIntegration implements BlockHoundIntegration {

    @Override
    public void applyTo(BlockHound.Builder builder) {
        builder.allowBlockingCallsInside("java.security.SecureRandom", "nextBytes");
    }
}
