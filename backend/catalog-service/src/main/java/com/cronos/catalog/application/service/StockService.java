package com.cronos.catalog.application.service;

import com.cronos.catalog.application.dto.Reservation;
import com.cronos.catalog.application.dto.StockItem;
import com.cronos.catalog.application.port.in.ManageStockUseCase;
import com.cronos.catalog.application.port.out.ProductRepositoryPort;
import com.cronos.catalog.application.port.out.StockMovementRepositoryPort;
import com.cronos.catalog.application.port.out.StockReservationRepositoryPort;
import com.cronos.catalog.domain.exception.CatalogException;
import com.cronos.catalog.domain.model.Product;
import com.cronos.catalog.domain.model.StockMovement;
import com.cronos.catalog.domain.model.StockReservation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

@Service
public class StockService implements ManageStockUseCase {

    private static final Logger log = LoggerFactory.getLogger(StockService.class);

    private final ProductRepositoryPort products;
    private final StockReservationRepositoryPort reservations;
    private final StockMovementRepositoryPort movements;

    public StockService(ProductRepositoryPort products, StockReservationRepositoryPort reservations,
                        StockMovementRepositoryPort movements) {
        this.products = products;
        this.reservations = reservations;
        this.movements = movements;
    }

    @Override
    @Transactional
    public Reservation reserve(UUID orderId, List<StockItem> requested) {
        // Same product twice in the order = one line; sorted ids keep the lock order stable (no deadlocks).
        Map<UUID, Integer> quantities = new TreeMap<>();
        for (StockItem item : requested) {
            if (item.quantity() <= 0) {
                throw CatalogException.invalid("Quantity must be positive");
            }
            quantities.merge(item.productId(), item.quantity(), Integer::sum);
        }
        if (quantities.isEmpty()) {
            throw CatalogException.invalid("At least one item is required");
        }

        List<StockReservation> existing = reservations.lockByOrderId(orderId);
        if (!existing.isEmpty()) {
            boolean same = existing.size() == quantities.size() && existing.stream().allMatch(r ->
                    !r.isReleased() && Integer.valueOf(r.getQuantity()).equals(quantities.get(r.getProductId())));
            if (!same) {
                throw CatalogException.conflict("RESERVATION_EXISTS", "This order already has a different stock reservation");
            }
            return describe(orderId, existing);
        }

        List<StockReservation> created = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : quantities.entrySet()) {
            UUID productId = entry.getKey();
            int quantity = entry.getValue();
            Product product = products.findById(productId).filter(Product::isAvailable).orElseThrow(() ->
                    CatalogException.conflict("PRODUCT_UNAVAILABLE", "A product in your order is no longer available"));
            if (!products.decrementStock(productId, quantity)) {
                throw CatalogException.conflict("INSUFFICIENT_STOCK", "Insufficient stock for " + product.getName());
            }
            created.add(reservations.save(StockReservation.hold(orderId, productId, quantity, product.getPrice())));
            movements.save(StockMovement.record(productId, -quantity, products.currentStock(productId),
                    StockMovement.Reason.RESERVATION, "order:" + orderId, null));
        }
        log.info("Stock reserved for order {} ({} lines)", orderId, created.size());
        return describe(orderId, created);
    }

    @Override
    @Transactional
    public int release(UUID orderId) {
        int released = 0;
        for (StockReservation reservation : reservations.lockByOrderId(orderId)) {
            if (reservation.isReleased()) {
                continue;
            }
            products.adjustStock(reservation.getProductId(), reservation.getQuantity());
            movements.save(StockMovement.record(reservation.getProductId(), reservation.getQuantity(),
                    products.currentStock(reservation.getProductId()),
                    StockMovement.Reason.RELEASE, "order:" + orderId, null));
            reservation.release();
            reservations.save(reservation);
            released++;
        }
        if (released > 0) {
            log.info("Stock released for order {} ({} lines)", orderId, released);
        }
        return released;
    }

    @Override
    @Transactional
    public void confirm(UUID orderId) {
        List<StockReservation> held = reservations.lockByOrderId(orderId);
        if (held.isEmpty()) {
            throw CatalogException.notFound("Reservation");
        }
        // Check every line before changing any, so a released line leaves the others untouched.
        if (held.stream().anyMatch(StockReservation::isReleased)) {
            throw CatalogException.conflict("RESERVATION_RELEASED", "The stock for this order was already released");
        }
        held.forEach(r -> { r.confirm(); reservations.save(r); });
    }

    @Override
    @Transactional
    public int adjust(UUID productId, int delta, String note, String actor) {
        if (delta == 0) {
            throw CatalogException.invalid("Adjustment must not be zero");
        }
        if (!products.existsById(productId)) {
            throw CatalogException.notFound("Product");
        }
        if (!products.adjustStock(productId, delta)) {
            throw CatalogException.conflict("INSUFFICIENT_STOCK", "Stock cannot go below zero");
        }
        int stockAfter = products.currentStock(productId);
        movements.save(StockMovement.record(productId, delta, stockAfter, StockMovement.Reason.ADJUSTMENT, note, actor));
        return stockAfter;
    }

    private Reservation describe(UUID orderId, List<StockReservation> held) {
        List<Reservation.Line> lines = new ArrayList<>();
        String currency = null;
        BigDecimal total = BigDecimal.ZERO;
        for (StockReservation r : held.stream().sorted(Comparator.comparing(StockReservation::getProductId)).toList()) {
            Product p = products.findById(r.getProductId()).orElseThrow(() -> CatalogException.notFound("Product"));
            if (currency != null && !currency.equals(p.getCurrency())) {
                throw CatalogException.conflict("MIXED_CURRENCY", "Products with different currencies cannot share an order");
            }
            currency = p.getCurrency();
            total = total.add(r.lineTotal());
            lines.add(new Reservation.Line(p.getId(), p.getName(), p.getBrand().name(), p.getImageUrl(),
                    r.getUnitPrice(), r.getQuantity(), r.lineTotal()));
        }
        return new Reservation(orderId, currency, lines, total);
    }
}
