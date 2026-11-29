package com.cronos.catalog.infrastructure.adapter.in.web;

import com.cronos.catalog.application.dto.BrandView;
import com.cronos.catalog.application.port.in.BrowseCatalogUseCase;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/brands")
public class BrandController {

    private final BrowseCatalogUseCase catalog;

    public BrandController(BrowseCatalogUseCase catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public List<BrandView> list() {
        return catalog.getBrands();
    }

    @GetMapping("/{idOrSlug}")
    public BrandView get(@PathVariable String idOrSlug) {
        return catalog.getBrand(idOrSlug);
    }
}
