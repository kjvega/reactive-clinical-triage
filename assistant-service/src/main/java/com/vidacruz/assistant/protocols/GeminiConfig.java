package com.vidacruz.assistant.protocols;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import org.springframework.ai.google.genai.GoogleGenAiEmbeddingConnectionDetails;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(GeminiProperties.class)
class GeminiConfig {

    /**
     * Replaces the client of Spring AI, which has no timeout: a slow Gemini would hold its threads forever.
     * It does not retry either, because the circuit breaker decides when to call again.
     */
    @Bean
    Client geminiHttpClient(GeminiProperties properties) {
        return Client.builder()
                .apiKey(properties.apiKey())
                .httpOptions(HttpOptions.builder()
                        .baseUrl(properties.baseUrl())
                        .timeout((int) properties.timeout().toMillis())
                        .retryOptions(HttpRetryOptions.builder().attempts(1))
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
