package com.cronos.catalog.infrastructure.adapter.in.web;

import com.cronos.catalog.application.dto.Reservation;
import com.cronos.catalog.application.dto.StockItem;
import com.cronos.catalog.application.port.in.ManageStockUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Service-to-service only (order-service): never routed by the gateway and requires the internal token. */
@RestController
@RequestMapping("/internal/stock/reservations")
public class InternalStockController {

    public record ItemRequest(@NotNull UUID productId, @NotNull @Min(1) @Max(99) Integer quantity) {}

    public record ReserveRequest(@NotNull UUID orderId, @NotEmpty @Size(max = 50) List<@Valid ItemRequest> items) {}

    private final ManageStockUseCase stock;

    public InternalStockController(ManageStockUseCase stock) {
        this.stock = stock;
    }

    @PostMapping
    public Reservation reserve(@Valid @RequestBody ReserveRequest request) {
        return stock.reserve(request.orderId(),
                request.items().stream().map(i -> new StockItem(i.productId(), i.quantity())).toList());
    }

    @PostMapping("/{orderId}/release")
    public Map<String, Object> release(@PathVariable UUID orderId) {
        return Map.of("released", stock.release(orderId));
    }

    @PostMapping("/{orderId}/confirm")
    public Map<String, Object> confirm(@PathVariable UUID orderId) {
        stock.confirm(orderId);
        return Map.of("confirmed", true);
    }
}
