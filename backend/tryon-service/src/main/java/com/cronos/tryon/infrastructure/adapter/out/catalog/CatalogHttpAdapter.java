package com.cronos.tryon.infrastructure.adapter.out.catalog;

import com.cronos.tryon.application.port.out.CatalogPort;
import com.cronos.tryon.application.port.out.CatalogProduct;
import com.cronos.tryon.domain.exception.TryOnException;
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

import java.util.Optional;
import java.util.UUID;

/**
 * catalog-service behind the CatalogPort. Reads the public product endpoint (the one the store uses), so it needs no
 * token and only ever sees products that are on sale. Short timeouts: a slow catalogue fails the request quickly.
 */
@Component
class CatalogHttpAdapter implements CatalogPort {

    private static final Logger log = LoggerFactory.getLogger(CatalogHttpAdapter.class);

    private final RestClient client;

    CatalogHttpAdapter(@Value("${app.catalog.url}") String baseUrl) {
        SimpleClientHttpRequestFactory timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(2000);
        timeouts.setReadTimeout(3000);
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(timeouts).build();
    }

    @Override
    public Optional<CatalogProduct> findProduct(UUID productId) {
        JsonNode product;
        try {
            product = client.get().uri("/api/products/{id}", productId).accept(MediaType.APPLICATION_JSON)
                    .retrieve().body(JsonNode.class);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 404) {
                return Optional.empty();
            }
            log.warn("Catalogue answered {} for product {}", e.getStatusCode().value(), productId);
            throw unavailable();
        } catch (RestClientException e) {
            log.warn("Catalogue could not be reached: {}", e.getClass().getSimpleName());
            throw unavailable();
        }
        String name = product == null ? "" : product.path("name").asText("");
        if (name.isBlank()) {
            log.warn("Catalogue answered without a name for product {}", productId);
            throw unavailable();
        }
        return Optional.of(new CatalogProduct(productId, name, product.path("brandName").asText(null)));
    }

    private static TryOnException unavailable() {
        return TryOnException.unavailable(TryOnException.CATALOG_UNAVAILABLE, "Catalog is temporarily unavailable");
    }
}
