package com.vidacruz.assistant.protocols;

/** The language model answered, but its answer cannot be traced back to the protocols. */
public class UnverifiableAnswerException extends RuntimeException {

    UnverifiableAnswerException(String reason) {
        super(reason);
    }
}
