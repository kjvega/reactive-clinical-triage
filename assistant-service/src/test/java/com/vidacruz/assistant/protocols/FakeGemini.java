package com.vidacruz.assistant.protocols;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

/** Responde como la API HTTP de Gemini, para que las pruebas cubran también el cliente real y su configuración. */
class FakeGemini {

    private static final int DIMENSIONS = 768;

    private final ObjectMapper json = new ObjectMapper();
    private final List<JsonNode> chatRequests = new CopyOnWriteArrayList<>();
    private final List<String> chatModels = new CopyOnWriteArrayList<>();
    private final AtomicInteger remainingFailures = new AtomicInteger();
    private final HttpServer server;

    private volatile List<String> answers;
    private volatile int status;
    private volatile String failingModel;
    private volatile Duration delay;

    FakeGemini() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", this::handle);
        server.start();
        reset();
    }

    String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    void reset() {
        answers = List.of();
        status = 200;
        failingModel = "";
        remainingFailures.set(Integer.MAX_VALUE);
        delay = Duration.ZERO;
        chatRequests.clear();
        chatModels.clear();
    }

    /** Da estas respuestas en orden y después repite la última. */
    void answersWith(String... modelAnswers) {
        answers = List.of(modelAnswers);
    }

    void failsWith(int httpStatus) {
        status = httpStatus;
    }

    /** Solo fallan los modelos cuyo nombre contiene este texto, y solo este número de veces. */
    void failsWith(int httpStatus, String model, int times) {
        failingModel = model;
        remainingFailures.set(times);
        status = httpStatus;
    }

    void takes(Duration time) {
        delay = time;
    }

    /** Modelos consultados, en orden, incluidas las llamadas que fallaron. */
    List<String> chatModels() {
        return chatModels;
    }

    List<JsonNode> chatRequests() {
        return chatRequests;
    }

    private void handle(HttpExchange exchange) throws IOException {
        var request = json.readTree(exchange.getRequestBody());
        var path = exchange.getRequestURI().getPath();
        var isChat = path.endsWith(":generateContent");
        var fails = status != 200 && path.contains(failingModel) && remainingFailures.getAndDecrement() > 0;
        var responseStatus = fails ? status : 200;
        if (isChat) {
            chatRequests.add(request);
            chatModels.add(path.substring(path.lastIndexOf('/') + 1, path.lastIndexOf(':')));
        }
        var body = fails ? Map.of("error", Map.of("code", status, "message", "fake failure"))
                : isChat ? chatResponse() : embeddingsResponse(request);
        if (isChat || fails) {
            pause();
        }
        var bytes = json.writeValueAsBytes(body);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(responseStatus, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private void pause() {
        try {
            Thread.sleep(delay);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    private Object chatResponse() {
        var answer = answers.get(Math.min(chatRequests.size(), answers.size()) - 1);
        return Map.of("modelVersion", "fake", "candidates", List.of(Map.of(
                "content", Map.of("role", "model", "parts", List.of(Map.of("text", answer))),
                "finishReason", "STOP")));
    }

    private Object embeddingsResponse(JsonNode request) {
        var embeddings = new ArrayList<Object>();
        for (var text : request.findValuesAsText("text")) {
            embeddings.add(Map.of("values", embeddingOf(text)));
        }
        return Map.of("embeddings", embeddings);
    }

    /** Un eje por tema: los textos del mismo tema son idénticos y los demás no tienen nada en común. */
    private static List<Integer> embeddingOf(String text) {
        var lowerCase = text.toLowerCase(Locale.ROOT);
        var topic = lowerCase.contains("sepsis") ? 0
                : lowerCase.contains("hipertensiva") ? 1
                : lowerCase.contains("pediátrica") ? 2 : 3;
        return IntStream.range(0, DIMENSIONS).mapToObj(axis -> axis == topic ? 1 : 0).toList();
    }
}
