package com.cronos.catalog.application.dto;

import com.cronos.catalog.domain.model.StockMovement;

import java.time.LocalDateTime;
import java.util.UUID;

public record MovementView(Long id, UUID productId, int delta, int stockAfter, String reason, String reference,
                           String actor, LocalDateTime createdAt) {

    public static MovementView of(StockMovement m) {
        return new MovementView(m.id(), m.productId(), m.delta(), m.stockAfter(), m.reason().name(), m.reference(),
                m.actor(), m.createdAt());
    }
}
