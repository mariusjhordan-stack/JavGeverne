package com.cronos.catalog.infrastructure.adapter.in.web;

import com.cronos.catalog.application.dto.ProductView;
import com.cronos.catalog.application.port.in.ManageProductsUseCase;
import com.cronos.catalog.application.port.in.ManageStockUseCase;
import com.cronos.catalog.infrastructure.adapter.in.web.dto.ProductCreateRequest;
import com.cronos.catalog.infrastructure.adapter.in.web.dto.ProductUpdateRequest;
import com.cronos.catalog.infrastructure.security.RequestUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/products")
public class AdminProductController {

    public record StockAdjustmentRequest(@NotNull @Min(-100000) @Max(100000) Integer delta, @Size(max = 255) String note) {}

    private final ManageProductsUseCase products;
    private final ManageStockUseCase stock;

    public AdminProductController(ManageProductsUseCase products, ManageStockUseCase stock) {
        this.products = products;
        this.stock = stock;
    }

    @GetMapping
    public Page<ProductView> list(@RequestParam(required = false) String q,
                                  @RequestParam(required = false) String sort,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "24") int size) {
        return Pages.of(products.listAll(q, sort, page, size));
    }

    @GetMapping("/{id}")
    public ProductView get(@PathVariable UUID id) {
        return products.getProduct(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductView create(@Valid @RequestBody ProductCreateRequest request, @AuthenticationPrincipal RequestUser admin) {
        return products.create(request.toCommand(), admin.email());
    }

    @PutMapping("/{id}")
    public ProductView update(@PathVariable UUID id, @Valid @RequestBody ProductUpdateRequest request) {
        return products.update(id, request.toCommand());
    }

    @PostMapping("/{id}/stock-adjustments")
    public Map<String, Object> adjustStock(@PathVariable UUID id, @Valid @RequestBody StockAdjustmentRequest request,
                                           @AuthenticationPrincipal RequestUser admin) {
        int after = stock.adjust(id, request.delta(), request.note(), admin.email());
        return Map.of("productId", id, "stock", after);
    }
}
