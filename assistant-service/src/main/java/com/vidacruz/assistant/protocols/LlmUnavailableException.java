package com.vidacruz.assistant.protocols;

public class LlmUnavailableException extends RuntimeException {

    LlmUnavailableException(String message) {
        super(message);
    }

    LlmUnavailableException(Throwable cause) {
        super("The language model is unavailable", cause);
    }
}
