package com.cronos.catalog.domain.model;

import java.time.LocalDateTime;
import java.util.UUID;

/** One line of the stock ledger: every change of stock leaves one, so the history can be audited. */
public record StockMovement(Long id, UUID productId, int delta, int stockAfter, Reason reason, String reference,
                            String actor, LocalDateTime createdAt) {

    public enum Reason { INITIAL, RESERVATION, RELEASE, ADJUSTMENT }

    /** A new movement, before it is stored (no id or date yet). */
    public static StockMovement record(UUID productId, int delta, int stockAfter, Reason reason, String reference, String actor) {
        return new StockMovement(null, productId, delta, stockAfter, reason, reference, actor, null);
    }
}
