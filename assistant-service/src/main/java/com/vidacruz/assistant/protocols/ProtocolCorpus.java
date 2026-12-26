package com.vidacruz.assistant.protocols;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/** El único contenido clínico que puede usar el asistente. */
@Component
class ProtocolCorpus {

    private final List<ProtocolSection> sections;

    ProtocolCorpus(@Value("classpath:protocols/corpus.json") Resource corpus, ObjectMapper json) throws IOException {
        try (var input = corpus.getInputStream()) {
            this.sections = Arrays.stream(json.readValue(input, Protocol[].class))
                    .flatMap(protocol -> protocol.sections().stream()
                            .map(section -> new ProtocolSection(
                                    protocol.id(), protocol.title(), section.name(), section.content())))
                    .toList();
        }
    }

    List<ProtocolSection> sections() {
        return sections;
    }

    private record Protocol(String id, String title, List<Section> sections) {
    }

    private record Section(String name, String content) {
    }
}
