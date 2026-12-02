package com.cronos.catalog.infrastructure.adapter.out.gemini;

import com.cronos.catalog.application.dto.ChatMessage;
import com.cronos.catalog.application.port.out.LanguageModelPort;
import com.cronos.catalog.domain.exception.CatalogException;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Google Gemini behind the LanguageModelPort. Server-side only: the API key travels in a header and is never
 * logged or returned. Tries configured models in order, hedges slow requests, and rests the ones that fail.
 */
@Component
class GeminiAdapter implements LanguageModelPort {

    private static final Logger log = LoggerFactory.getLogger(GeminiAdapter.class);

    private static final long BUDGET_NANOS = Duration.ofSeconds(17).toNanos();
    private static final long ATTEMPT_NANOS = Duration.ofSeconds(12).toNanos();
    private static final long MIN_ATTEMPT_NANOS = Duration.ofSeconds(2).toNanos();
    private static final long HEDGE_DELAY_NANOS = Duration.ofSeconds(4).toNanos();

    private final String baseUrl;
    private final HttpClient httpClient;
    private final String apiKey;
    private final List<String> models;
    private final Map<String, Long> restingUntil = new ConcurrentHashMap<>();

    GeminiAdapter(@Value("${app.gemini.base-url}") String baseUrl,
                        @Value("${app.gemini.api-key}") String apiKey,
                        @Value("${app.gemini.models}") List<String> models) {
        this.baseUrl = baseUrl;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .version(HttpClient.Version.HTTP_1_1)
                .build();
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

    /** Returns the first model text, starting a second attempt when the first is slow. */
    private String generate(Map<String, Object> body) {
        if (apiKey.isBlank()) {
            throw unavailable();
        }
        long now = System.currentTimeMillis();
        long deadline = System.nanoTime() + BUDGET_NANOS;
        // Healthy models in their configured order; resting ones only as a last resort, soonest to recover first.
        List<String> order = models.stream()
                .sorted(Comparator.comparingLong(m -> Math.max(now, restingUntil.getOrDefault(m, 0L)))).toList();
        int healthyCount = (int) order.stream()
                .filter(m -> restingUntil.getOrDefault(m, 0L) <= now).count();
        if (order.isEmpty()) {
            throw unavailable();
        }
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        ExecutorCompletionService<AttemptResult> completions = new ExecutorCompletionService<>(executor);
        Map<Future<AttemptResult>, RunningAttempt> running = new HashMap<>();
        int nextModel = 0;
        boolean hedged = false;
        long hedgeAt = System.nanoTime() + HEDGE_DELAY_NANOS;
        try {
            nextModel = startAttempt(order, nextModel, body, deadline, completions, running);
            Future<AttemptResult> finished = null;
            while (!running.isEmpty()) {
                if (finished == null) {
                    finished = completions.poll();
                }
                if (finished != null) {
                    RunningAttempt attempt = running.remove(finished);
                    Future<AttemptResult> completed = finished;
                    finished = null;
                    if (attempt == null) {
                        continue;
                    }
                    try {
                        AttemptResult result = completed.get();
                        if (!result.text().isEmpty()) {
                            return result.text();
                        }
                        if (result.restSeconds() > 0) {
                            rest(attempt.model(), result.restSeconds());
                        } else if (result.transport() && result.slowTransport()) {
                            rest(attempt.model(), 10);
                        }
                    } catch (ExecutionException e) {
                        // An unexpected failure is another failed model; never log its message or the key.
                        log.warn("Gemini model {} failed: {}", attempt.model(),
                                e.getCause().getClass().getSimpleName());
                        rest(attempt.model(), 45);
                    } catch (CancellationException ignored) {
                        // A timed-out attempt was already handled below.
                    }
                    if (nextModel < order.size()) {
                        nextModel = startAttempt(order, nextModel, body, deadline, completions, running);
                    }
                    continue;
                }

                long current = System.nanoTime();
                for (var entry : List.copyOf(running.entrySet())) {
                    RunningAttempt attempt = entry.getValue();
                    if (current >= attempt.expiresAt() && !entry.getKey().isDone()) {
                        entry.getKey().cancel(true);
                        running.remove(entry.getKey());
                        log.warn("Gemini model {} could not be reached: attempt exceeded {} ms",
                                attempt.model(), attempt.timeout().toMillis());
                        rest(attempt.model(), 30);
                        if (nextModel < order.size()) {
                            nextModel = startAttempt(order, nextModel, body, deadline, completions, running);
                        }
                    }
                }
                if (!hedged && current >= hedgeAt) {
                    if (running.size() == 1 && deadline - current >= MIN_ATTEMPT_NANOS) {
                        String model = nextModel < healthyCount ? order.get(nextModel)
                                : running.values().iterator().next().model();
                        if (startAttempt(model, body, deadline, completions, running)
                                && nextModel < healthyCount) {
                            nextModel++;
                        }
                    }
                    hedged = true;
                }
                if (running.isEmpty()) {
                    break;
                }
                long wakeAt = Math.min(deadline, running.values().stream()
                        .mapToLong(RunningAttempt::expiresAt).min().orElse(deadline));
                if (!hedged) {
                    wakeAt = Math.min(wakeAt, hedgeAt);
                }
                finished = completions.poll(Math.max(1, wakeAt - System.nanoTime()), TimeUnit.NANOSECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } finally {
            running.keySet().forEach(task -> task.cancel(true));
            executor.shutdownNow();
        }
        throw unavailable();
    }

    private int startAttempt(List<String> order, int nextModel, Map<String, Object> body, long deadline,
                             ExecutorCompletionService<AttemptResult> completions,
                             Map<Future<AttemptResult>, RunningAttempt> running) {
        if (nextModel < order.size() && deadline - System.nanoTime() >= MIN_ATTEMPT_NANOS) {
            if (startAttempt(order.get(nextModel), body, deadline, completions, running)) {
                return nextModel + 1;
            }
        }
        return nextModel;
    }

    private boolean startAttempt(String model, Map<String, Object> body, long deadline,
                              ExecutorCompletionService<AttemptResult> completions,
                              Map<Future<AttemptResult>, RunningAttempt> running) {
        long started = System.nanoTime();
        long remaining = deadline - started;
        if (remaining < MIN_ATTEMPT_NANOS) {
            return false;
        }
        Duration timeout = Duration.ofNanos(Math.min(ATTEMPT_NANOS, remaining));
        Future<AttemptResult> task = completions.submit(() -> tryModel(model, body, timeout));
        running.put(task, new RunningAttempt(model, timeout, started + timeout.toNanos()));
        return true;
    }

    private record RunningAttempt(String model, Duration timeout, long expiresAt) {}

    private void rest(String model, long seconds) {
        restingUntil.put(model, System.currentTimeMillis() + seconds * 1000);
    }

    private AttemptResult tryModel(String model, Map<String, Object> body, Duration timeout) {
        JsonNode response;
        Map<String, Object> request = body;
        if (model.startsWith("gemma")) { // Gemma rejects the thinking level
            Map<String, Object> config = new HashMap<>();
            ((Map<?, ?>) body.get("generationConfig")).forEach((k, v) -> config.put(String.valueOf(k), v));
            config.remove("thinkingConfig");
            request = new HashMap<>(body);
            request.put("generationConfig", config);
        }
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        RestClient client = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
        long started = System.nanoTime();
        try {
            response = client.post().uri("/v1beta/models/{model}:generateContent", model)
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve().body(JsonNode.class);
        } catch (RestClientResponseException e) {
            log.warn("Gemini model {} answered with status {}: {}: {}", model,
                    e.getStatusCode().value(), e.getClass().getSimpleName(), causeMessage(e));
            int code = e.getStatusCode().value();
            return new AttemptResult("", false, false, code == 429 ? 600 : code >= 500 ? 45 : 3600);
        } catch (RestClientException e) {
            log.warn("Gemini model {} could not be reached: {}: {}", model,
                    e.getClass().getSimpleName(), causeMessage(e));
            if (hasCause(e, HttpTimeoutException.class) || hasCause(e, SocketTimeoutException.class)
                    || hasCause(e, InterruptedIOException.class)) {
                return new AttemptResult("", false, false, 30);
            }
            if (e instanceof ResourceAccessException || hasCause(e, IOException.class)
                    || causeMessage(e).toLowerCase(java.util.Locale.ROOT).contains("connection reset")) {
                return new AttemptResult("", true, System.nanoTime() - started >= Duration.ofSeconds(1).toNanos(), 0);
            }
            return new AttemptResult("", false, false, 45);
        }
        StringBuilder text = new StringBuilder();
        if (response != null) {
            for (JsonNode part : response.path("candidates").path(0).path("content").path("parts")) {
                if (!part.path("thought").asBoolean(false)) {
                    text.append(part.path("text").asText(""));
                }
            }
        }
        return new AttemptResult(text.toString(), false, false, 0);
    }

    private record AttemptResult(String text, boolean transport, boolean slowTransport, long restSeconds) {}

    private static boolean hasCause(Throwable error, Class<? extends Throwable> type) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (type.isInstance(cause)) {
                return true;
            }
        }
        return false;
    }

    private String causeMessage(RestClientException error) {
        String message = error.getMostSpecificCause().getMessage();
        if (message == null) {
            return "";
        }
        if (!apiKey.isEmpty()) {
            message = message.replace(apiKey, "[redacted]");
        }
        message = message.replace('\n', ' ').replace('\r', ' ');
        return message.substring(0, Math.min(message.length(), 200));
    }

    private static CatalogException unavailable() {
        return CatalogException.unavailable(UNAVAILABLE, "The advisor is not available right now");
    }
}
