package com.vidacruz.assistant.protocols;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("assistant.gemini")
record GeminiProperties(String apiKey, String baseUrl, Duration timeout, String fallbackChatModel) {
}
