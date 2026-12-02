package com.cronos.catalog.infrastructure.adapter.out.gemini;

import com.cronos.catalog.application.dto.ChatMessage;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class GeminiAdapterTest {

    private static final byte[] ANSWER = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"fast answer\"}]}}]}"
            .getBytes(StandardCharsets.UTF_8);

    @Test
    void hedgesSlowModelAndReturnsFastModelResponse() throws Exception {
        CountDownLatch releaseSlow = new CountDownLatch(1);
        AtomicInteger fastRequests = new AtomicInteger();
        HttpServer server = server();
        server.createContext("/v1beta/models/slow:generateContent", exchange -> {
            try {
                releaseSlow.await();
                respond(exchange, 200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                exchange.close();
            }
        });
        server.createContext("/v1beta/models/fast:generateContent", exchange -> {
            fastRequests.incrementAndGet();
            respond(exchange, 200);
        });
        server.start();
        try {
            long started = System.nanoTime();
            assertThat(adapter(server, "slow", "fast").generateJson("answer", List.of(new ChatMessage("user", "hi")), Map.of("type", "OBJECT")))
                    .isEqualTo("fast answer");
            assertThat(TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - started)).isBetween(4L, 10L);
            assertThat(fastRequests).hasValue(1);
        } finally {
            releaseSlow.countDown();
            server.stop(0);
        }
    }

    @Test
    void startsNextModelImmediatelyAfter503() throws Exception {
        HttpServer server = server();
        server.createContext("/v1beta/models/overloaded:generateContent", exchange -> respond(exchange, 503));
        server.createContext("/v1beta/models/fast:generateContent", exchange -> respond(exchange, 200));
        server.start();
        try {
            long started = System.nanoTime();
            assertThat(adapter(server, "overloaded", "fast").generateJson("answer", List.of(new ChatMessage("user", "hi")), Map.of("type", "OBJECT")))
                    .isEqualTo("fast answer");
            assertThat(System.nanoTime() - started).isLessThan(Duration.ofSeconds(4).toNanos());
        } finally {
            server.stop(0);
        }
    }

    private static HttpServer server() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        return server;
    }

    private static GeminiAdapter adapter(HttpServer server, String... models) {
        return new GeminiAdapter("http://127.0.0.1:" + server.getAddress().getPort(), "test-key", List.of(models));
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status) throws IOException {
        exchange.getRequestBody().readAllBytes();
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, ANSWER.length);
        exchange.getResponseBody().write(ANSWER);
        exchange.close();
    }
}
