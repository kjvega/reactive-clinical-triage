package com.vidacruz.assistant.protocols;

import java.util.List;

/** Una respuesta sin fuentes significa que ningún protocolo cubre la pregunta. */
record ProtocolAnswer(String text, List<ProtocolSection> sources) {

    static final ProtocolAnswer NO_PROTOCOL =
            new ProtocolAnswer("No existe un protocolo disponible para responder a esta pregunta.", List.of());
}
