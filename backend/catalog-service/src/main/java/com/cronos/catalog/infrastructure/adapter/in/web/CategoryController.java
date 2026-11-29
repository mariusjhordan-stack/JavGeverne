package com.cronos.catalog.infrastructure.adapter.in.web;

import com.cronos.catalog.application.dto.CategoryView;
import com.cronos.catalog.application.port.in.BrowseCatalogUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/categories")
public class CategoryController {

    private final BrowseCatalogUseCase catalog;

    public CategoryController(BrowseCatalogUseCase catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public List<CategoryView> list() {
        return catalog.getCategories();
    }
}
