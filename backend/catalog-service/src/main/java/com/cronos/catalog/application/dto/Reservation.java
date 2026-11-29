package com.cronos.catalog.application.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** What the order service gets back: the catalogue's own prices, which the order must be charged at. */
public record Reservation(UUID orderId, String currency, List<Line> items, BigDecimal total) {

    public record Line(UUID productId, String name, String brandName, String imageUrl,
                       BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {}
}
