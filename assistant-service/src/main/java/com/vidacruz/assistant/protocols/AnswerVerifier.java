package com.vidacruz.assistant.protocols;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Acepta una respuesta solo si cada afirmación cita literalmente una sección encontrada y todas sus cifras aparecen
 * en esa cita. No puede detectar una afirmación que interprete mal una cita correcta; por eso cada una muestra su
 * sección.
 */
@Component
class AnswerVerifier {

    static final String SCHEMA = """
            {"type": "OBJECT", "required": ["supported", "claims"], "properties": {
              "supported": {"type": "BOOLEAN"},
              "claims": {"type": "ARRAY", "items": {
                "type": "OBJECT", "required": ["text", "source", "quote"], "properties": {
                  "text": {"type": "STRING"}, "source": {"type": "STRING"}, "quote": {"type": "STRING"}}}}}}
            """;

    /** Una cita más corta, como un solo artículo, coincidiría con casi cualquier sección. */
    private static final int MIN_QUOTE_LENGTH = 10;

    private static final Pattern FIGURE = Pattern.compile("\\d+(?:[.,]\\d+)?");
    private static final Pattern EDGE_PUNCTUATION = Pattern.compile("^[\\s\"'«»“”.;:,]+|[\\s\"'«»“”.;:,]+$");

    private final ObjectMapper json;

    AnswerVerifier(ObjectMapper json) {
        this.json = json;
    }

    ProtocolAnswer verify(String modelAnswer, Map<String, ProtocolSection> retrieved) {
        var answer = parse(modelAnswer);
        if (!answer.supported()) {
            return ProtocolAnswer.NO_PROTOCOL;
        }
        if (answer.claims() == null || answer.claims().isEmpty()) {
            throw new UnverifiableAnswerException("The answer has no claims");
        }
        var sources = new LinkedHashSet<ProtocolSection>();
        for (var claim : answer.claims()) {
            sources.add(verifiedSource(claim, retrieved));
        }
        var text = answer.claims().stream()
                .map(claim -> withCitation(claim, retrieved.get(claim.source())))
                .collect(Collectors.joining("\n"));
        return new ProtocolAnswer(text, List.copyOf(sources));
    }

    private ModelAnswer parse(String modelAnswer) {
        try {
            var answer = json.readValue(modelAnswer, ModelAnswer.class);
            if (answer == null || answer.supported() == null) {
                throw new UnverifiableAnswerException("The answer does not say whether it is supported");
            }
            return answer;
        } catch (JsonProcessingException error) {
            throw new UnverifiableAnswerException("The answer is not valid JSON");
        }
    }

    private ProtocolSection verifiedSource(Claim claim, Map<String, ProtocolSection> retrieved) {
        if (claim == null || claim.text() == null || claim.text().isBlank() || claim.quote() == null) {
            throw new UnverifiableAnswerException("A claim is incomplete");
        }
        var source = retrieved.get(claim.source());
        if (source == null) {
            throw new UnverifiableAnswerException("A claim cites a source that was not retrieved");
        }
        var quote = normalize(claim.quote());
        if (quote.length() < MIN_QUOTE_LENGTH
                || !normalize(source.citableText()).contains(quote)
                || normalize(source.heading()).contains(quote)) {
            throw new UnverifiableAnswerException("A quote is not in " + source.protocol());
        }
        if (!figures(claim.quote()).containsAll(figures(claim.text().replace(source.protocol(), "")))) {
            throw new UnverifiableAnswerException("A figure is not in the quote from " + source.protocol());
        }
        return source;
    }

    private static String withCitation(Claim claim, ProtocolSection source) {
        return "%s [%s, %s]".formatted(claim.text().strip(), source.protocol(), source.section());
    }

    private static String normalize(String text) {
        var singleSpaced = text.replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return EDGE_PUNCTUATION.matcher(singleSpaced).replaceAll("");
    }

    private static Set<String> figures(String text) {
        return FIGURE.matcher(text).results()
                .map(MatchResult::group)
                .map(figure -> figure.replace(',', '.'))
                .collect(Collectors.toCollection(HashSet::new));
    }

    private record ModelAnswer(Boolean supported, List<Claim> claims) {
    }

    private record Claim(String text, String source, String quote) {
    }
}
