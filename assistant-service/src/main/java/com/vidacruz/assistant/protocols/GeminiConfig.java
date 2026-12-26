package com.vidacruz.assistant.protocols;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import java.util.List;
import org.springframework.ai.google.genai.GoogleGenAiEmbeddingConnectionDetails;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(GeminiProperties.class)
class GeminiConfig {

    /**
     * Sustituye al cliente de Spring AI, que no tiene tiempo límite: un Gemini lento retendría sus hilos para
     * siempre. Tampoco reintenta, porque {@link GeminiClient} decide cuándo volver a llamar. Limitar los intentos a
     * uno no basta: el cliente dormiría más de un segundo antes de informar el último error.
     */
    @Bean
    Client geminiHttpClient(GeminiProperties properties) {
        return Client.builder()
                .apiKey(properties.apiKey())
                .httpOptions(HttpOptions.builder()
                        .baseUrl(properties.baseUrl())
                        .timeout((int) properties.timeout().toMillis())
                        .retryOptions(HttpRetryOptions.builder().attempts(1).httpStatusCodes(List.of()))
                        .build())
                .build();
    }

    @Bean
    GoogleGenAiEmbeddingConnectionDetails geminiEmbeddingConnection(Client client, GeminiProperties properties) {
        return GoogleGenAiEmbeddingConnectionDetails.builder()
                .apiKey(properties.apiKey())
                .genAiClient(client)
                .build();
    }
}
