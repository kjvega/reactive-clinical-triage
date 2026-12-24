package com.vidacruz.assistant.protocols;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AnswerVerifierTest {

    private static final ProtocolSection SEPSIS = new ProtocolSection(
            "PROTO-002", "Sepsis", "Acciones iniciales",
            "Lactato y hemocultivos antes del antibiótico. Antibiótico de amplio espectro en la primera hora. "
                    + "Fluidoterapia con 30 ml/kg de cristaloides.");

    private final AnswerVerifier verifier = new AnswerVerifier(new ObjectMapper());

    @Test
    void acceptsAClaimWithALiteralQuoteAndCitesItsSection() {
        var answer = verify(claim(
                "Administrar 30 ml/kg de cristaloides.", "F1", "\\\"fluidoterapia con  30 ml/kg de cristaloides\\\""));

        assertThat(answer.text())
                .isEqualTo("Administrar 30 ml/kg de cristaloides. [PROTO-002, Acciones iniciales]");
        assertThat(answer.sources()).containsExactly(SEPSIS);
    }

    @Test
    void listsEachSourceOnce() {
        var claim = claim("En la primera hora.", "F1", "Antibiótico de amplio espectro en la primera hora");

        assertThat(verify(claim + "," + claim).sources()).hasSize(1);
    }

    @Test
    void discardsAnyTextWhenTheModelFindsNoSupport() {
        var answer = verifier.verify(
                "{\"supported\": false, \"claims\": [" + claim("Usar metformina.", "F1", "x") + "]}",
                Map.of("F1", SEPSIS));

        assertThat(answer).isEqualTo(ProtocolAnswer.NO_PROTOCOL);
    }

    @Test
    void rejectsASourceThatWasNotRetrieved() {
        assertRejected(claim("En la primera hora.", "PROTO-999", "Antibiótico de amplio espectro en la primera hora"));
    }

    @Test
    void rejectsAnInventedQuote() {
        assertRejected(claim("Dar vancomicina.", "F1", "Vancomicina en la primera hora"));
    }

    @Test
    void rejectsAFigureThatIsNotInTheQuote() {
        assertRejected(claim("Administrar 50 ml/kg.", "F1", "Fluidoterapia con 30 ml/kg de cristaloides"));
    }

    @Test
    void rejectsAQuoteTooShortToProveAnything() {
        assertRejected(claim("Dar de alta.", "F1", "de"));
    }

    @Test
    void acceptsAQuoteThatIncludesTheSectionName() {
        var answer = verify(claim("Pedir lactato y hemocultivos.", "F1",
                "Acciones iniciales: Lactato y hemocultivos antes del antibiótico"));

        assertThat(answer.sources()).containsExactly(SEPSIS);
    }

    @Test
    void rejectsAQuoteOfTheHeadingAlone() {
        assertRejected(claim("Actuar rápido.", "F1", "Sepsis. Acciones iniciales:"));
    }

    @Test
    void rejectsTheWholeAnswerIfOneClaimIsInvalid() {
        assertRejected(claim("En la primera hora.", "F1", "Antibiótico de amplio espectro en la primera hora")
                + "," + claim("Dar vancomicina.", "F1", "Vancomicina en la primera hora"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{}", "Use antibiotics", "{\"supported\": true}",
            "{\"supported\": true, \"claims\": []}", "{\"supported\": true, \"claims\": [null]}",
            "{\"supported\": true, \"claims\": [{\"text\": \"Sin cita\", \"source\": \"F1\"}]}"})
    void rejectsAnswersWithoutTheExpectedStructure(String modelAnswer) {
        assertThatThrownBy(() -> verifier.verify(modelAnswer, Map.of("F1", SEPSIS)))
                .isInstanceOf(UnverifiableAnswerException.class);
    }

    private void assertRejected(String claims) {
        assertThatThrownBy(() -> verify(claims)).isInstanceOf(UnverifiableAnswerException.class);
    }

    private ProtocolAnswer verify(String claims) {
        return verifier.verify("{\"supported\": true, \"claims\": [" + claims + "]}", Map.of("F1", SEPSIS));
    }

    private static String claim(String text, String source, String quote) {
        return "{\"text\": \"%s\", \"source\": \"%s\", \"quote\": \"%s\"}".formatted(text, source, quote);
    }
}
