package com.cronos.tryon.infrastructure.adapter.in.web;

import com.cronos.tryon.application.dto.DesignView;
import com.cronos.tryon.application.port.in.BrowseDesignsUseCase;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Public: the storefront loads every design once and draws watches from them. */
@RestController
@RequestMapping("/api/tryon/designs")
public class DesignController {

    private final BrowseDesignsUseCase designs;

    public DesignController(BrowseDesignsUseCase designs) {
        this.designs = designs;
    }

    /** Same for every visitor and rarely changed, so browsers and proxies may keep it for five minutes. */
    @GetMapping
    public ResponseEntity<List<DesignView>> list() {
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "public, max-age=300").body(designs.listDesigns());
    }

    @GetMapping("/{productId}")
    public DesignView get(@PathVariable UUID productId) {
        return designs.getDesign(productId);
    }
}
