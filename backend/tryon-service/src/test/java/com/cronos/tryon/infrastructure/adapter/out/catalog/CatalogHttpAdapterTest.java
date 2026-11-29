package com.cronos.tryon.infrastructure.adapter.out.catalog;

import com.cronos.tryon.application.port.out.CatalogProduct;
import com.cronos.tryon.domain.exception.TryOnException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The adapter against a stand-in for catalog-service that answers like the real one. */
class CatalogHttpAdapterTest {

    static final String KNOWN = "a1b2c3d4-0001-4000-8000-000000000001";
    static final String BROKEN = "a1b2c3d4-0002-4000-8000-000000000002";
    static final String NAMELESS = "a1b2c3d4-0003-4000-8000-000000000003";
    static final String SLOW = "a1b2c3d4-0004-4000-8000-000000000004";
    static HttpServer catalogue;
    static CatalogHttpAdapter adapter;

    @BeforeAll
    static void start() throws IOException {
        catalogue = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        catalogue.setExecutor(Executors.newCachedThreadPool());
        catalogue.createContext("/api/products/", exchange -> {
            String id = exchange.getRequestURI().getPath().substring("/api/products/".length());
            int status = 200;
            String body;
            switch (id) {
                case KNOWN -> body = "{\"id\":\"" + KNOWN + "\",\"name\":\"Rolex Submariner Date\",\"brandName\":\"Rolex\",\"price\":9150.00}";
                case NAMELESS -> body = "{\"id\":\"" + NAMELESS + "\"}";
                case BROKEN -> {
                    status = 500;
                    body = "{\"error\":\"Internal server error\",\"code\":\"INTERNAL_ERROR\"}";
                }
                case SLOW -> {
                    try {
                        Thread.sleep(4_000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    body = "{\"id\":\"" + SLOW + "\",\"name\":\"Late\",\"brandName\":\"Late\"}";
                }
                default -> {
                    status = 404;
                    body = "{\"error\":\"Product not found\",\"code\":\"NOT_FOUND\"}";
                }
            }
            byte[] out = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            try {
                exchange.sendResponseHeaders(status, out.length);
                exchange.getResponseBody().write(out);
            } catch (IOException ignored) {
                // the client gave up (timeout test)
            }
            exchange.close();
        });
        catalogue.start();
        adapter = new CatalogHttpAdapter("http://127.0.0.1:" + catalogue.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        catalogue.stop(0);
    }

    static void unavailable(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOf(TryOnException.class)
                .extracting("kind", "code").containsExactly(TryOnException.Kind.UNAVAILABLE, "CATALOG_UNAVAILABLE");
    }

    @Test
    void readsNameAndBrand() {
        assertThat(adapter.findProduct(UUID.fromString(KNOWN)))
                .contains(new CatalogProduct(UUID.fromString(KNOWN), "Rolex Submariner Date", "Rolex"));
    }

    @Test
    void unknownProductIsEmpty() {
        assertThat(adapter.findProduct(UUID.randomUUID())).isEmpty();
    }

    @Test
    void errorsAndOddAnswersMeanTheCatalogueIsUnavailable() {
        unavailable(() -> adapter.findProduct(UUID.fromString(BROKEN)));
        unavailable(() -> adapter.findProduct(UUID.fromString(NAMELESS)));
        unavailable(() -> new CatalogHttpAdapter("http://127.0.0.1:1").findProduct(UUID.randomUUID()));
    }

    @Test
    void aSlowCatalogueTimesOutAfterAboutThreeSeconds() {
        long start = System.nanoTime();
        unavailable(() -> adapter.findProduct(UUID.fromString(SLOW)));
        assertThat((System.nanoTime() - start) / 1_000_000).isBetween(2_500L, 3_900L);
    }
}
