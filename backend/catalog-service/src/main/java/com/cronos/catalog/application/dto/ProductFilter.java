package com.cronos.catalog.application.dto;

import java.math.BigDecimal;

/** Search as the customer or the admin asked for it; every field is optional. */
public record ProductFilter(String query, Long brandId, Long categoryId, BigDecimal minPrice, BigDecimal maxPrice,
                            String movementType, Boolean featured, boolean includeInactive) {

    public static ProductFilter everything(String query) {
        return new ProductFilter(query, null, null, null, null, null, null, true);
    }

    public static ProductFilter onSale() {
        return new ProductFilter(null, null, null, null, null, null, null, false);
    }
}
