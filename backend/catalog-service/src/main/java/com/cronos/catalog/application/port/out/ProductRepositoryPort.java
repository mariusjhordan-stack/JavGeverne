package com.cronos.catalog.application.port.out;

import com.cronos.catalog.application.dto.PageResult;
import com.cronos.catalog.domain.model.Product;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Where products are kept. Products always come back with their brand and category. */
public interface ProductRepositoryPort {

    PageResult<Product> search(ProductCriteria criteria, ProductSort sort, int page, int size);

    Optional<Product> findById(UUID id);

    List<Product> findFeatured();

    List<Product> findLowStock(int threshold);

    boolean existsById(UUID id);

    boolean existsByReferenceNumber(String referenceNumber);

    /** Inserts or updates; returns the product as stored (id and dates filled in). */
    Product save(Product product);

    /** Atomic: takes the units only while the product is active and enough remain, so two orders cannot oversell. */
    boolean decrementStock(UUID id, int quantity);

    /** Atomic: fails (false) if the stock would go below zero. */
    boolean adjustStock(UUID id, int delta);

    int currentStock(UUID id);

    long count();

    long countActive();

    long countActiveByBrand(Long brandId);

    long totalUnitsInStock();
}
