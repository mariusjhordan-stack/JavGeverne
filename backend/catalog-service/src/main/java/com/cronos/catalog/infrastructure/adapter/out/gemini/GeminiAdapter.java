package com.cronos.catalog.infrastructure.adapter.out.gemini;

import com.cronos.catalog.application.dto.ChatMessage;
import com.cronos.catalog.application.port.out.LanguageModelPort;
import com.cronos.catalog.domain.exception.CatalogException;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Google Gemini behind the LanguageModelPort. Server-side only: the API key travels in a header and is never
 * logged or returned. Tries the configured models in turn and rests the ones that fail.
 */
@Component
class GeminiAdapter implements LanguageModelPort {

    private static final Logger log = LoggerFactory.getLogger(GeminiAdapter.class);

    private final RestClient client;
    private final String apiKey;
    private final List<String> models;
    private final Map<String, Long> restingUntil = new ConcurrentHashMap<>();

    GeminiAdapter(@Value("${app.gemini.base-url}") String baseUrl,
                        @Value("${app.gemini.api-key}") String apiKey,
                        @Value("${app.gemini.models}") List<String> models) {
        SimpleClientHttpRequestFactory timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(2000);
        timeouts.setReadTimeout(6000);
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(timeouts).build();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.models = models;
    }

    @Override
    public String generateJson(String instructions, List<ChatMessage> conversation, Map<String, Object> schema) {
        return generate(Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", instructions))),
                "contents", conversation.stream().map(m -> Map.of(
                        "role", m.role(), "parts", List.of(Map.of("text", m.text())))).toList(),
                "generationConfig", Map.of("temperature", 0.3, "maxOutputTokens", 2048,
                        "thinkingConfig", Map.of("thinkingLevel", "low"),
                        "responseMimeType", "application/json", "responseSchema", schema)));
    }

    /** Returns the text of the first candidate, moving to the next model when one is overloaded or fails. */
    private String generate(Map<String, Object> body) {
        if (apiKey.isBlank()) {
            throw unavailable();
        }
        long now = System.currentTimeMillis();
        long deadline = now + 8_000; // plus one last attempt stays under the gateway's 20 s
        // Healthy models in their configured order; resting ones only as a last resort, soonest to recover first.
        List<String> order = models.stream()
                .sorted(Comparator.comparingLong(m -> Math.max(now, restingUntil.getOrDefault(m, 0L)))).toList();
        for (String model : order) {
            if (System.currentTimeMillis() > deadline) {
                break;
            }
            String text = tryModel(model, body);
            if (!text.isEmpty()) {
                return text;
            }
        }
        throw unavailable();
    }

    private void rest(String model, long seconds) {
        restingUntil.put(model, System.currentTimeMillis() + seconds * 1000);
    }

    private String tryModel(String model, Map<String, Object> body) {
        JsonNode response;
        Map<String, Object> request = body;
        if (model.startsWith("gemma")) { // Gemma rejects the thinking level
            Map<String, Object> config = new HashMap<>();
            ((Map<?, ?>) body.get("generationConfig")).forEach((k, v) -> config.put(String.valueOf(k), v));
            config.remove("thinkingConfig");
            request = new HashMap<>(body);
            request.put("generationConfig", config);
        }
        try {
            response = client.post().uri("/v1beta/models/{model}:generateContent", model)
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve().body(JsonNode.class);
        } catch (RestClientResponseException e) {
            log.warn("Gemini model {} answered with status {}", model, e.getStatusCode().value());
            int code = e.getStatusCode().value();
            rest(model, code == 429 ? 600 : code >= 500 ? 45 : 3600);
            return "";
        } catch (RestClientException e) {
            log.warn("Gemini model {} could not be reached: {}", model, e.getClass().getSimpleName());
            rest(model, 45);
            return "";
        }
        StringBuilder text = new StringBuilder();
        if (response != null) {
            for (JsonNode part : response.path("candidates").path(0).path("content").path("parts")) {
                if (!part.path("thought").asBoolean(false)) {
                    text.append(part.path("text").asText(""));
                }
            }
        }
        return text.toString();
    }

    private static CatalogException unavailable() {
        return CatalogException.unavailable(UNAVAILABLE, "The advisor is not available right now");
    }
}
