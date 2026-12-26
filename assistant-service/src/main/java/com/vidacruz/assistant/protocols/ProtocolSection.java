package com.vidacruz.assistant.protocols;

record ProtocolSection(String protocol, String title, String section, String content) {

    /** Lo que el modelo lee y puede citar. El encabezado importa: indica si algo está contraindicado. */
    String citableText() {
        return heading() + content;
    }

    String heading() {
        return title + ". " + section + ": ";
    }

    /** El título da contexto a las secciones cuyo contenido no nombra la enfermedad. */
    String searchableText() {
        return title + "\n" + section + "\n" + content;
    }
}
