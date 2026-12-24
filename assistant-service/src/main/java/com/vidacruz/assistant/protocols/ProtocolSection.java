package com.vidacruz.assistant.protocols;

record ProtocolSection(String protocol, String title, String section, String content) {

    /** What the model reads and may quote. The heading matters: it says if something is contraindicated. */
    String citableText() {
        return heading() + content;
    }

    String heading() {
        return title + ". " + section + ": ";
    }

    /** The title gives context to sections whose content does not name the disease. */
    String searchableText() {
        return title + "\n" + section + "\n" + content;
    }
}
