package com.cronos.catalog.infrastructure.adapter.in.web;

import com.cronos.catalog.application.dto.InventorySummary;
import com.cronos.catalog.application.dto.MovementView;
import com.cronos.catalog.application.port.in.InventoryReportUseCase;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/inventory")
public class AdminInventoryController {

    private final InventoryReportUseCase inventory;

    public AdminInventoryController(InventoryReportUseCase inventory) {
        this.inventory = inventory;
    }

    @GetMapping("/summary")
    public InventorySummary summary() {
        return inventory.summary();
    }

    @GetMapping("/movements")
    public Page<MovementView> movements(@RequestParam(required = false) UUID productId,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "30") int size) {
        return Pages.of(inventory.movements(productId, page, size));
    }
}
