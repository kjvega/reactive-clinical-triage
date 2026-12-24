package com.vidacruz.assistant.protocols;

record ProtocolSection(String protocol, String title, String section, String content) {

    /** The title gives context to sections whose content does not name the disease. */
    String searchableText() {
        return title + "\n" + section + "\n" + content;
    }
}
