package com.cronos.tryon.application.port.out;

import java.util.Optional;
import java.util.UUID;

/** The product catalogue (catalog-service). */
public interface CatalogPort {

    /**
     * The product as the store shows it; empty when the catalogue does not know it or no longer sells it.
     * Throws TryOnException CATALOG_UNAVAILABLE when the catalogue cannot answer.
     */
    Optional<CatalogProduct> findProduct(UUID productId);
}
