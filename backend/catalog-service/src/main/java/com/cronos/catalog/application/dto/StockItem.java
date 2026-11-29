package com.cronos.catalog.application.dto;

import java.util.UUID;

public record StockItem(UUID productId, int quantity) {}
