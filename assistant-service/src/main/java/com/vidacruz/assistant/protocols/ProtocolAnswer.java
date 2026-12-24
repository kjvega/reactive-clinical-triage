package com.vidacruz.assistant.protocols;

import java.util.List;

/** An answer without sources means that no protocol covers the question. */
record ProtocolAnswer(String text, List<ProtocolSection> sources) {

    static final ProtocolAnswer NO_PROTOCOL =
            new ProtocolAnswer("No existe un protocolo disponible para responder a esta pregunta.", List.of());
}
