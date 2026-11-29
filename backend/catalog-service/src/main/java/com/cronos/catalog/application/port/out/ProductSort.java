package com.cronos.catalog.application.port.out;

import java.util.Optional;

/** Orders the catalogue can be listed in. */
public enum ProductSort {
    NEWEST("newest"), PRICE_ASC("price_asc"), PRICE_DESC("price_desc"), NAME("name");

    private final String key;

    ProductSort(String key) { this.key = key; }

    /** null or blank = newest. */
    public static Optional<ProductSort> from(String key) {
        if (key == null || key.isBlank()) return Optional.of(NEWEST);
        for (ProductSort sort : values()) if (sort.key.equals(key)) return Optional.of(sort);
        return Optional.empty();
    }
}
