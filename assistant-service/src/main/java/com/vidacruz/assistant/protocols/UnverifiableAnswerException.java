package com.vidacruz.assistant.protocols;

/** El modelo de lenguaje respondió, pero su respuesta no se puede comprobar con los protocolos. */
public class UnverifiableAnswerException extends RuntimeException {

    UnverifiableAnswerException(String reason) {
        super(reason);
    }
}
