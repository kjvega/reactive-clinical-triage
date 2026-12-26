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
     * Replaces the client of Spring AI, which has no timeout: a slow Gemini would hold its threads forever.
     * It does not retry either, because {@link GeminiClient} decides when to call again. Limiting the attempts to
     * one is not enough: the client would still sleep for over a second before reporting the last error.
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
