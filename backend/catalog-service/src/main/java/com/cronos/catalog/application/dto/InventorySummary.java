package com.cronos.catalog.application.dto;

import java.util.List;

public record InventorySummary(long totalProducts, long activeProducts, long unitsInStock, int lowStockThreshold,
                               List<ProductView> lowStock) {}
