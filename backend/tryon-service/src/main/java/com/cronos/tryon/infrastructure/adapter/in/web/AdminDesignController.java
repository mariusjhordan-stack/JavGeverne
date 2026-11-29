package com.cronos.tryon.infrastructure.adapter.in.web;

import com.cronos.tryon.application.dto.DesignView;
import com.cronos.tryon.application.port.in.ManageDesignsUseCase;
import com.cronos.tryon.infrastructure.adapter.in.web.dto.DesignRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** Administrator only (/api/admin/** requires ADMIN in SecurityConfig). */
@RestController
@RequestMapping("/api/admin/tryon/designs")
public class AdminDesignController {

    private final ManageDesignsUseCase designs;

    public AdminDesignController(ManageDesignsUseCase designs) {
        this.designs = designs;
    }

    @PutMapping("/{productId}")
    public DesignView save(@PathVariable UUID productId, @RequestBody DesignRequest request) {
        return designs.saveDesign(productId, request.traits());
    }

    @DeleteMapping("/{productId}")
    public ResponseEntity<Void> delete(@PathVariable UUID productId) {
        designs.deleteDesign(productId);
        return ResponseEntity.noContent().build();
    }
}
