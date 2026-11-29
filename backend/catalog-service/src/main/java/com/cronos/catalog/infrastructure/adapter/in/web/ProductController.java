package com.cronos.catalog.infrastructure.adapter.in.web;

import com.cronos.catalog.application.dto.ProductFilter;
import com.cronos.catalog.application.dto.ProductView;
import com.cronos.catalog.application.port.in.BrowseCatalogUseCase;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final BrowseCatalogUseCase catalog;

    public ProductController(BrowseCatalogUseCase catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public Page<ProductView> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long brandId,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String movementType,
            @RequestParam(required = false) Boolean featured,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return Pages.of(catalog.findProducts(
                new ProductFilter(q, brandId, categoryId, minPrice, maxPrice, movementType, featured, false), sort, page, size));
    }

    @GetMapping("/featured")
    public List<ProductView> featured() {
        return catalog.getFeaturedProducts();
    }

    @GetMapping("/{id}")
    public ProductView get(@PathVariable UUID id) {
        return catalog.getActiveProduct(id);
    }
}
