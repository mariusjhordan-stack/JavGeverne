package com.cronos.catalog.domain.model;

import com.cronos.catalog.domain.exception.CatalogException;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Units of one product held for one order while it is being paid.
 * RESERVED → CONFIRMED when paid, or RESERVED → RELEASED when cancelled. A released line never comes back.
 */
public class StockReservation {

    public enum Status { RESERVED, CONFIRMED, RELEASED }

    private final UUID id;
    private final UUID orderId;
    private final UUID productId;
    private final int quantity;
    private final BigDecimal unitPrice;
    private Status status;

    public StockReservation(UUID id, UUID orderId, UUID productId, int quantity, BigDecimal unitPrice, Status status) {
        this.id = id;
        this.orderId = orderId;
        this.productId = productId;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.status = status;
    }

    /** A new reservation at the catalogue price of the moment. */
    public static StockReservation hold(UUID orderId, UUID productId, int quantity, BigDecimal unitPrice) {
        return new StockReservation(null, orderId, productId, quantity, unitPrice, Status.RESERVED);
    }

    public boolean isReleased() {
        return status == Status.RELEASED;
    }

    public void release() {
        status = Status.RELEASED;
    }

    public void confirm() {
        if (isReleased()) {
            throw CatalogException.conflict("RESERVATION_RELEASED", "The stock for this order was already released");
        }
        status = Status.CONFIRMED;
    }

    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }

    public UUID getId() { return id; }
    public UUID getOrderId() { return orderId; }
    public UUID getProductId() { return productId; }
    public int getQuantity() { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public Status getStatus() { return status; }

}
