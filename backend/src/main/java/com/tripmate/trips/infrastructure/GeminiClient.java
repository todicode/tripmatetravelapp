package com.tripmate.trips.infrastructure;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Google AI Studio (Gemini) text generation that must answer with JSON. */
@Component
public class GeminiClient {
    /** Thrown with the HTTP status so callers can tell "busy" (429) from a real failure. */
    public static class Failure extends java.io.IOException {
        public final int status;

        public Failure(int status) {
            super("Gemini status " + status);
            this.status = status;
        }
    }

    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper json;
    private final String key;
    private final String model;

    public GeminiClient(
            ObjectMapper json,
            @Value("${tripmate.ai.api-key:}") String key,
            @Value("${tripmate.ai.model:gemini-3.5-flash-lite}") String model) {
        this.json = json;
        this.key = key == null ? "" : key.trim();
        this.model = model == null || model.isBlank() ? "gemini-3.5-flash-lite" : model.trim();
    }

    public boolean enabled() {
        return !key.isEmpty();
    }

    /** Returns the parsed JSON answer. */
    public JsonNode generateJson(String system, String prompt)
            throws java.io.IOException, InterruptedException {
        var body =
                json.writeValueAsString(
                        Map.of(
                                "systemInstruction", Map.of("parts", List.of(Map.of("text", system))),
                                "contents",
                                        List.of(
                                                Map.of(
                                                        "role",
                                                        "user",
                                                        "parts",
                                                        List.of(Map.of("text", prompt)))),
                                "generationConfig",
                                        Map.of("responseMimeType", "application/json", "temperature", 0.4)));
        var request =
                HttpRequest.newBuilder(
                                URI.create(
                                        "https://generativelanguage.googleapis.com/v1beta/models/"
                                                + model
                                                + ":generateContent"))
                        .timeout(Duration.ofSeconds(45))
                        .header("Content-Type", "application/json")
                        .header("x-goog-api-key", key)
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new Failure(response.statusCode());
        var text =
                json.readTree(response.body())
                        .path("candidates")
                        .path(0)
                        .path("content")
                        .path("parts")
                        .path(0)
                        .path("text")
                        .asText("");
        if (text.isBlank()) throw new java.io.IOException("Gemini returned no text");
        return json.readTree(text);
    }
}
